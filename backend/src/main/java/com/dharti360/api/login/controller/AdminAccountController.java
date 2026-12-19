package com.dharti360.api.login.controller;

import com.dharti360.api.login.model.*;
import com.dharti360.api.login.view.AccountView;
import com.dharti360.api.login.service.LoginService;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.*;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/accounts")
public class AdminAccountController {
    private final LoginService login;

    public AdminAccountController(LoginService login) {
        this.login = login;
    }

    public record StaffRegistration(String name, String email, String password, Role role) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AccountView provision(@RequestBody StaffRegistration request) {
        return login.provisionStaff(request.name(), request.email(), request.password(), request.role());
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> error(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode())
                .body(Map.of("message", error.getReason() == null ? "Request failed." : error.getReason()));
    }
}
