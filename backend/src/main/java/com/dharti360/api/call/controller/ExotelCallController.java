package com.dharti360.api.call.controller;

import com.dharti360.api.call.service.CallAgentService;
import com.dharti360.api.call.service.SpeechService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;

/**
 * Exotel webhooks. Exotel does not sign requests, so every URL carries a private key:
 * /api/call/exotel/{key}/gather, /step, /recorded, /missed and /audio/{clip}.mp3. Set DHARTI_CALL_KEY.
 * Exotel's docs say GET with query parameters; the new Flow Builder says POST. Both are accepted
 * (query string, form body or JSON body).
 */
@RestController
@RequestMapping("/api/call/exotel/{key}")
public class ExotelCallController {
    private static final Logger log = LoggerFactory.getLogger(ExotelCallController.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final CallAgentService agent;
    private final SpeechService speech;
    private final String key;
    private final String publicBase;

    public ExotelCallController(CallAgentService agent, SpeechService speech,
                                @Value("${dharti.call.key:}") String key,
                                @Value("${dharti.call.public-base-url:}") String publicBase) {
        this.agent = agent;
        this.speech = speech;
        this.key = key;
        this.publicBase = publicBase;
    }

    private void check(String supplied) {
        if (!key.matches("[a-f0-9]{48}") || !MessageDigest.isEqual(
                key.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    /** Query string and form fields, plus a JSON body if Exotel sends one. */
    private static Map<String, String> fields(HttpServletRequest request) {
        Map<String, String> fields = new HashMap<>();
        request.getParameterMap().forEach((name, values) -> { if (values.length > 0) fields.put(name, values[0]); });
        String type = request.getContentType();
        if (type != null && type.toLowerCase().contains("json")) {
            try {
                byte[] body = request.getInputStream().readNBytes(32768);
                if (body.length > 0) {
                    JSON.readTree(body).properties().forEach(e -> {
                        if (e.getValue().isValueNode()) fields.putIfAbsent(e.getKey(), e.getValue().asString());
                    });
                }
            } catch (IOException | RuntimeException e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
            }
        }
        return fields;
    }

    /** Exotel sends digits wrapped in quotes, for example "\"12\"". */
    private static String digits(String raw) {
        return raw == null ? "" : raw.replaceAll("[\"\\s#*]", "");
    }

    /** Indian mobile number without +91 or 0. */
    static String phone(String raw) {
        String p = raw == null ? "" : raw.replaceAll("[\\s()-]", "").replaceFirst("^(?:\\+?91|0091|0)(?=[6-9]\\d{9}$)", "");
        return p.matches("[6-9]\\d{9}") ? p : "0000000000";
    }

    private static String sid(Map<String, String> f) {
        String raw = f.get("CallSid");
        if (raw == null || !raw.matches("[A-Za-z0-9._:-]{1,120}")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return raw;
    }

    private static String caller(Map<String, String> f) {
        return phone(f.getOrDefault("CallFrom", f.get("From")));
    }

    private String base(HttpServletRequest request) {
        return publicBase.isBlank()
                ? request.getScheme() + "://" + request.getServerName()
                        + (request.getServerPort() == 80 || request.getServerPort() == 443 ? "" : ":" + request.getServerPort())
                : publicBase;
    }

    @RequestMapping(value = "/gather", method = {RequestMethod.GET, RequestMethod.POST}, produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> gather(@PathVariable String key, HttpServletRequest request) {
        check(key);
        Map<String, String> f = fields(request);
        log.info("Exotel {} gather {}", request.getMethod(), f.get("CallSid"));
        return agent.gather(sid(f), base(request) + "/api/call/exotel/" + key + "/audio");
    }

    /** P1 Passthru after the Gather. 302 (Failed branch) = put the caller through to staff. Empty body always. */
    @RequestMapping(value = "/step", method = {RequestMethod.GET, RequestMethod.POST})
    public ResponseEntity<Void> step(@PathVariable String key, HttpServletRequest request) {
        check(key);
        Map<String, String> f = fields(request);
        log.info("Exotel {} step {} digits={}", request.getMethod(), f.get("CallSid"), f.get("digits"));
        boolean staff = agent.step(sid(f), caller(f), digits(f.get("digits")));
        return ResponseEntity.status(staff ? HttpStatus.FOUND : HttpStatus.OK).build();
    }

    /** Passthru after the Connect box: attaches the voicemail recording to the complaint, if there is one. */
    @RequestMapping(value = "/recorded", method = {RequestMethod.GET, RequestMethod.POST})
    public ResponseEntity<Void> recorded(@PathVariable String key, HttpServletRequest request) {
        check(key);
        Map<String, String> f = fields(request);
        log.info("Exotel {} recorded {} url={}", request.getMethod(), f.get("CallSid"), f.get("RecordingUrl") != null);
        agent.recorded(sid(f), caller(f), f.get("RecordingUrl"));
        return ResponseEntity.ok().build();
    }

    /** Passthru in the missed-call flow: adds the caller to the officer's callback list. */
    @RequestMapping(value = "/missed", method = {RequestMethod.GET, RequestMethod.POST})
    public ResponseEntity<Void> missed(@PathVariable String key, HttpServletRequest request) {
        check(key);
        Map<String, String> f = fields(request);
        agent.missed(sid(f), caller(f));
        return ResponseEntity.ok().build();
    }

    /** Link to the bilingual "after the beep" clip, for the Voicemail box greeting. */
    @GetMapping("/greeting")
    public Map<String, String> greeting(@PathVariable String key, HttpServletRequest request) {
        check(key);
        return Map.of("audio_url", base(request) + "/api/call/exotel/" + key + "/audio/" + agent.recordGreetingClip());
    }

    @RequestMapping(value = "/audio/{clip}", method = {RequestMethod.GET, RequestMethod.HEAD})
    public ResponseEntity<byte[]> audio(@PathVariable String key, @PathVariable String clip, HttpServletRequest request) {
        check(key);
        log.info("Exotel {} audio {} from {}", request.getMethod(), clip, request.getHeader("User-Agent"));
        return speech.read(clip)
                .map(bytes -> ResponseEntity.ok().contentType(MediaType.parseMediaType(clip.endsWith(".mp3") ? "audio/mpeg" : "audio/wav")).body(bytes))
                .orElse(ResponseEntity.notFound().build());
    }
}
