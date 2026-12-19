package com.dharti360.api.login.controller;

import com.dharti360.api.login.model.*;
import com.dharti360.api.farmer.view.FarmerProfileInput;
import com.dharti360.api.sarpanch.view.SarpanchProfileInput;
import com.dharti360.api.operator.view.OperatorProfileInput;
import com.dharti360.api.login.view.AccountView;
import com.dharti360.api.login.service.*;
import jakarta.servlet.http.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.util.Map;

@RestController
@RequestMapping("/api/login")
public class LoginController {
    private final LoginService login;
    private final SessionService sessions;
    private final ObjectProvider<ClientRegistrationRepository> googleConfig;

    public LoginController(LoginService login, SessionService sessions,
                           ObjectProvider<ClientRegistrationRepository> googleConfig) {
        this.login = login;
        this.sessions = sessions;
        this.googleConfig = googleConfig;
    }

    public record Registration(String name, Role role, FarmerProfileInput farmerProfile,
                               SarpanchProfileInput sarpanchProfile, OperatorProfileInput operatorProfile) {}

    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("token", token.getToken(), "header", token.getHeaderName());
    }

    @GetMapping("/options")
    public Map<String, Boolean> options() {
        return Map.of("googleEnabled", googleConfig.getIfAvailable() != null);
    }

    @GetMapping("/google")
    public void google(@RequestParam(defaultValue = "false") boolean admin,
                       @RequestParam(defaultValue = "login") String intent, HttpServletRequest request,
                       HttpServletResponse response) throws java.io.IOException {
        if (googleConfig.getIfAvailable() == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Google sign-in is not configured.");
        }
        request.getSession().removeAttribute(SessionService.GOOGLE_PROFILE);
        request.getSession().setAttribute(SessionService.ADMIN_PORTAL, admin);
        request.getSession().setAttribute(SessionService.GOOGLE_INTENT, "signup".equals(intent) ? "signup" : "login");
        response.sendRedirect("/oauth2/authorization/google");
    }
    @GetMapping("/google-profile")
    public GoogleProfile googleProfile(HttpServletRequest request) {
        var session = request.getSession(false);
        var profile = session == null ? null : (GoogleProfile) session.getAttribute(SessionService.GOOGLE_PROFILE);
        if (profile == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Google session expired.");
        // The provider's stable subject stays on the server.
        return new GoogleProfile(null, profile.email(), profile.name());
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountView register(@RequestBody Registration registration, HttpServletRequest request, HttpServletResponse response) {
        var session = request.getSession(false);
        var profile = session == null ? null : (GoogleProfile) session.getAttribute(SessionService.GOOGLE_PROFILE);
        if (profile == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Google session expired.");
        }
        var account = login.register(registration.name(), registration.role(), profile, registration.farmerProfile(),
                registration.sarpanchProfile(), registration.operatorProfile());
        sessions.signIn(account, request, response);
        return account;
    }

    @GetMapping("/me")
    public AccountView me(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof AccountView account)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        return account;
    }

    @ExceptionHandler(ResponseStatusException.class)
    public org.springframework.http.ResponseEntity<Map<String, String>> error(ResponseStatusException exception) {
        return org.springframework.http.ResponseEntity.status(exception.getStatusCode())
                .body(Map.of("message", exception.getReason() == null ? "Request failed." : exception.getReason()));
    }
}
