package com.dharti360.api.sarpanch.controller;

import com.dharti360.api.login.model.Role;
import com.dharti360.api.profile.service.ProfileAccess;
import com.dharti360.api.sarpanch.service.SarpanchService;
import com.dharti360.api.sarpanch.view.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.Map;

@RestController
@RequestMapping("/api/sarpanch/profile")
public class SarpanchController {
    private final SarpanchService profiles;
    public SarpanchController(SarpanchService profiles) { this.profiles = profiles; }

    @GetMapping
    public SarpanchProfileView get(Authentication authentication) {
        return profiles.get(ProfileAccess.require(authentication, Role.SARPANCH).id());
    }

    @PutMapping
    public SarpanchProfileView update(@RequestBody SarpanchProfileInput input, Authentication authentication) {
        return profiles.update(ProfileAccess.require(authentication, Role.SARPANCH).id(), input);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> error(ResponseStatusException exception) {
        return ResponseEntity.status(exception.getStatusCode()).body(Map.of("message", exception.getReason()));
    }
}
