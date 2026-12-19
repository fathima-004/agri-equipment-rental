package com.dharti360.api.call.controller;

import com.dharti360.api.call.service.CallAgentService;
import com.dharti360.api.call.service.SpeechService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

/**
 * Exotel webhooks. Exotel does not sign requests, so every URL carries a private key:
 * /api/call/exotel/{key}/gather, /step, /route, /recorded, /missed and /audio/{clip}.wav. Set DHARTI_CALL_KEY (48 hex characters).
 */
@RestController
@RequestMapping("/api/call/exotel/{key}")
public class ExotelCallController {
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
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND);
        }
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

    private static String sid(String raw) {
        if (raw == null || !raw.matches("[A-Za-z0-9._:-]{1,120}")) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        return raw;
    }

    private String base(HttpServletRequest request) {
        return publicBase.isBlank()
                ? request.getScheme() + "://" + request.getServerName()
                        + (request.getServerPort() == 80 || request.getServerPort() == 443 ? "" : ":" + request.getServerPort())
                : publicBase;
    }

    @GetMapping(value = "/gather", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> gather(@PathVariable String key, @RequestParam("CallSid") String callSid,
                                      HttpServletRequest request) {
        check(key);
        return agent.gather(sid(callSid), base(request) + "/api/call/exotel/" + key + "/audio");
    }

    private static String caller(String callFrom, String from) {
        return phone(callFrom != null ? callFrom : from);
    }

    /** P1 Passthru, right after the Gather. 302 = put the caller through to staff (Connect box). Empty body always. */
    @GetMapping("/step")
    public ResponseEntity<Void> step(@PathVariable String key, @RequestParam("CallSid") String callSid,
                                     @RequestParam(value = "CallFrom", required = false) String callFrom,
                                     @RequestParam(value = "From", required = false) String from,
                                     @RequestParam(value = "digits", required = false) String digits) {
        check(key);
        boolean staff = agent.step(sid(callSid), caller(callFrom, from), digits(digits));
        return ResponseEntity.status(staff ? HttpStatus.FOUND : HttpStatus.OK).build();
    }

    /** P2 Passthru. 302 = go to the Voicemail box to record a complaint; 200 = back to the Gather. */
    @GetMapping("/route")
    public ResponseEntity<Void> route(@PathVariable String key, @RequestParam("CallSid") String callSid) {
        check(key);
        return ResponseEntity.status(agent.route(sid(callSid)) ? HttpStatus.FOUND : HttpStatus.OK).build();
    }

    /** P3 Passthru, after the Voicemail box: saves the complaint and the officer callback. */
    @GetMapping("/recorded")
    public ResponseEntity<Void> recorded(@PathVariable String key, @RequestParam("CallSid") String callSid,
                                         @RequestParam(value = "CallFrom", required = false) String callFrom,
                                         @RequestParam(value = "From", required = false) String from,
                                         @RequestParam(value = "RecordingUrl", required = false) String recordingUrl) {
        check(key);
        agent.recorded(sid(callSid), caller(callFrom, from), recordingUrl);
        return ResponseEntity.ok().build();
    }

    /** Passthru in the missed-call flow: adds the caller to the officer's callback list. */
    @GetMapping("/missed")
    public ResponseEntity<Void> missed(@PathVariable String key, @RequestParam("CallSid") String callSid,
                                       @RequestParam(value = "CallFrom", required = false) String callFrom,
                                       @RequestParam(value = "From", required = false) String from) {
        check(key);
        agent.missed(sid(callSid), caller(callFrom, from));
        return ResponseEntity.ok().build();
    }

    /** Link to the bilingual "after the beep" clip, for the Voicemail box greeting. */
    @GetMapping("/greeting")
    public Map<String, String> greeting(@PathVariable String key, HttpServletRequest request) {
        check(key);
        return Map.of("audio_url", base(request) + "/api/call/exotel/" + key + "/audio/" + agent.recordGreetingClip());
    }

    @GetMapping("/audio/{clip}")
    public ResponseEntity<byte[]> audio(@PathVariable String key, @PathVariable String clip) {
        check(key);
        return speech.read(clip)
                .map(bytes -> ResponseEntity.ok().contentType(MediaType.parseMediaType("audio/wav")).body(bytes))
                .orElse(ResponseEntity.notFound().build());
    }
}
