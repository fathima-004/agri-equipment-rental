package com.dharti360.api.call.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import tools.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.Writer;
import java.io.OutputStreamWriter;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Service;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;
import java.util.concurrent.*;
import java.util.regex.Pattern;

/** Turns a sentence into an MP3 with edge-tts (tools/tts.py) and caches it on disk. */
@Service
public class SpeechService {
    private static final Pattern CLIP = Pattern.compile("^[a-f0-9]{24}\\.(mp3|wav)$");
    private final Path dir;
    private final String python;
    private final ConcurrentMap<String, CompletableFuture<String>> making = new ConcurrentHashMap<>();
    private static final Logger log = LoggerFactory.getLogger(SpeechService.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    // One long-running "tts.py --serve" process: loading Python and edge-tts once saves about 1.3 s a clip.
    private Process worker;
    private Writer workerIn;
    private final AtomicLong ids = new AtomicLong();
    private final ConcurrentMap<String, CompletableFuture<Void>> waiting = new ConcurrentHashMap<>();

    public SpeechService(@Value("${dharti.call.audio-dir:./data/call-audio}") String dir,
                         @Value("${dharti.call.python:python}") String python) {
        this.dir = Path.of(dir);
        this.python = python;
    }

    public static String clipName(String lang, String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-1").digest((lang + "|" + text).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash).substring(0, 24) + ".mp3";
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Returns the clip file name, generating it if needed. Throws if speech fails. */
    public String speak(String lang, String text) {
        String name = clipName(lang, text);
        if (Files.exists(dir.resolve(name))) return name;
        try {
            return start(name, lang, text).get(25, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException("Speech failed", e);
        }
    }

    /** Starts making the clip in the background and returns at once. */
    public void prepare(String lang, String text) {
        String name = clipName(lang, text);
        if (!Files.exists(dir.resolve(name))) start(name, lang, text);
    }

    /** The clip if it is ready within the wait (Exotel allows 5 s per request), else empty. */
    public Optional<String> speakWithin(String lang, String text, long millis) {
        String name = clipName(lang, text);
        if (Files.exists(dir.resolve(name))) return Optional.of(name);
        try {
            return Optional.of(start(name, lang, text).get(millis, TimeUnit.MILLISECONDS));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private CompletableFuture<String> start(String name, String lang, String text) {
        CompletableFuture<String> job = making.computeIfAbsent(name, key -> CompletableFuture.supplyAsync(() -> {
            try {
                Files.createDirectories(dir);
                String out = dir.resolve(key).toString();
                CompletableFuture<Void> served = viaWorker(lang, out, text);
                if (served != null) {
                    served.get(20, TimeUnit.SECONDS);
                    return key;
                }
                Process process = new ProcessBuilder(python, "tools/tts.py", lang, out)
                        .redirectErrorStream(true).start();
                try (var stdin = process.getOutputStream()) {
                    stdin.write(text.getBytes(StandardCharsets.UTF_8));
                }
                if (!process.waitFor(20, TimeUnit.SECONDS) || process.exitValue() != 0) {
                    process.destroyForcibly();
                    throw new IllegalStateException("tts failed: " + new String(process.getInputStream().readAllBytes()));
                }
                return key;
            } catch (IOException | InterruptedException | ExecutionException | TimeoutException e) {
                throw new IllegalStateException(e);
            }
        }));
        job.whenComplete((r, e) -> making.remove(name, job));
        return job;
    }

    /** Sends the request to the worker; null if the worker cannot be used (then a one-off process runs). */
    private synchronized CompletableFuture<Void> viaWorker(String lang, String out, String text) {
        try {
            if (worker == null || !worker.isAlive()) {
                worker = new ProcessBuilder(python, "-u", "tools/tts.py", "--serve")
                        .redirectError(ProcessBuilder.Redirect.DISCARD).start();
                workerIn = new OutputStreamWriter(worker.getOutputStream(), StandardCharsets.UTF_8);
                Process mine = worker;
                Thread.startVirtualThread(() -> readReplies(mine));
            }
            String id = Long.toString(ids.incrementAndGet());
            CompletableFuture<Void> done = new CompletableFuture<>();
            waiting.put(id, done);
            workerIn.write(JSON.writeValueAsString(Map.of("id", id, "lang", lang, "out", out, "text", text)) + "\n");
            workerIn.flush();
            return done;
        } catch (IOException | RuntimeException e) {
            log.warn("Speech worker unavailable, using one process per clip: {}", e.getMessage());
            return null;
        }
    }

    private void readReplies(Process from) {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(from.getInputStream(), StandardCharsets.UTF_8))) {
            for (String line; (line = in.readLine()) != null; ) {
                String[] parts = line.split(" ", 3);
                CompletableFuture<Void> done = waiting.remove(parts[0]);
                if (done == null) continue;
                if (parts.length > 1 && parts[1].equals("ok")) done.complete(null);
                else done.completeExceptionally(new IllegalStateException(parts.length > 2 ? parts[2] : line));
            }
        } catch (IOException ignored) {
            // worker closed
        }
        waiting.values().forEach(f -> f.completeExceptionally(new IllegalStateException("speech worker stopped")));
        waiting.clear();
    }

    @PreDestroy
    synchronized void stopWorker() {
        if (worker != null) worker.destroy();
    }

    public Optional<byte[]> read(String name) {
        if (!CLIP.matcher(name).matches()) return Optional.empty();
        try {
            return Optional.of(Files.readAllBytes(dir.resolve(name)));
        } catch (IOException e) {
            return Optional.empty();
        }
    }
}
