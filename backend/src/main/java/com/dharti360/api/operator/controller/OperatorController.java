package com.dharti360.api.operator.controller;

import com.dharti360.api.login.model.Role;
import com.dharti360.api.profile.service.ProfileAccess;
import com.dharti360.api.operator.service.OperatorService;
import com.dharti360.api.operator.view.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.Map;

@RestController
@RequestMapping("/api/operator/profile")
public class OperatorController {
    private final OperatorService profiles;
    public OperatorController(OperatorService profiles) { this.profiles = profiles; }

    @GetMapping
    public OperatorProfileView get(Authentication authentication) {
        return profiles.get(ProfileAccess.require(authentication, Role.OPERATOR).id());
    }

    @PutMapping
    public OperatorProfileView update(@RequestBody OperatorProfileInput input, Authentication authentication) {
        return profiles.update(ProfileAccess.require(authentication, Role.OPERATOR).id(), input);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> error(ResponseStatusException exception) {
        return ResponseEntity.status(exception.getStatusCode()).body(Map.of("message", exception.getReason()));
    }
}
