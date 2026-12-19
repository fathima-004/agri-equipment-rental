package com.dharti360.api.call.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;
import java.util.concurrent.*;
import java.util.regex.Pattern;

/** Turns a sentence into an 8 kHz WAV with edge-tts (tools/tts.py) and caches it on disk. */
@Service
public class SpeechService {
    private static final Pattern CLIP = Pattern.compile("^[a-f0-9]{24}\\.wav$");
    private final Path dir;
    private final String python;
    private final ConcurrentMap<String, CompletableFuture<String>> making = new ConcurrentHashMap<>();

    public SpeechService(@Value("${dharti.call.audio-dir:./data/call-audio}") String dir,
                         @Value("${dharti.call.python:python}") String python) {
        this.dir = Path.of(dir);
        this.python = python;
    }

    public static String clipName(String lang, String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-1").digest((lang + "|" + text).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash).substring(0, 24) + ".wav";
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Returns the clip file name, generating it if needed. Throws if speech fails. */
    public String speak(String lang, String text) {
        String name = clipName(lang, text);
        if (Files.exists(dir.resolve(name))) return name;
        CompletableFuture<String> job = making.computeIfAbsent(name, key -> CompletableFuture.supplyAsync(() -> {
            try {
                Files.createDirectories(dir);
                Process process = new ProcessBuilder(python, "tools/tts.py", lang, dir.resolve(key).toString())
                        .redirectErrorStream(true).start();
                try (var stdin = process.getOutputStream()) {
                    stdin.write(text.getBytes(StandardCharsets.UTF_8));
                }
                if (!process.waitFor(20, TimeUnit.SECONDS) || process.exitValue() != 0) {
                    process.destroyForcibly();
                    throw new IllegalStateException("tts failed: " + new String(process.getInputStream().readAllBytes()));
                }
                return key;
            } catch (IOException | InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }));
        try {
            return job.get(25, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException("Speech failed", e);
        } finally {
            making.remove(name, job);
        }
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
