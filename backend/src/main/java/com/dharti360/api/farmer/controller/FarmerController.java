package com.dharti360.api.farmer.controller;

import com.dharti360.api.farmer.service.FarmerService;
import com.dharti360.api.farmer.view.*;
import com.dharti360.api.login.model.Role;
import com.dharti360.api.login.view.AccountView;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.Map;

@RestController
@RequestMapping("/api/farmer/profile")
public class FarmerController {
    private final FarmerService farmers;

    public FarmerController(FarmerService farmers) { this.farmers = farmers; }

    @GetMapping
    public FarmerProfileView get(Authentication authentication) {
        return farmers.get(account(authentication).id());
    }

    @PutMapping
    public FarmerProfileView update(@RequestBody FarmerProfileInput input, Authentication authentication) {
        return farmers.update(account(authentication).id(), input);
    }

    private AccountView account(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof AccountView account)
                || account.role() != Role.FARMER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Farmer access required.");
        }
        return account;
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> error(ResponseStatusException exception) {
        return ResponseEntity.status(exception.getStatusCode()).body(Map.of("message", exception.getReason()));
    }
}
