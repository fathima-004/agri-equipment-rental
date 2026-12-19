package com.dharti360.api.login.config;

import com.dharti360.api.login.model.GoogleProfile;
import com.dharti360.api.login.service.*;
import jakarta.servlet.http.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.server.ResponseStatusException;
import java.io.IOException;
import java.util.Locale;

@Configuration
public class LoginSecurity {
    @Bean
    SecurityContextRepository securityContexts() { return new HttpSessionSecurityContextRepository(); }

    @Bean
    SecurityFilterChain security(HttpSecurity http, SecurityContextRepository contexts,
                                 ObjectProvider<ClientRegistrationRepository> registrations,
                                 LoginService login, SessionService sessions) throws Exception {
        http.securityContext(config -> config.securityContextRepository(contexts))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/health", "/api/login/csrf", "/api/login/options", "/api/login/google",
                        "/api/login/register", "/api/login/google-profile", "/oauth2/**", "/login/oauth2/**", "/error").permitAll()
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .requestMatchers("/api/farmer/**").hasRole("FARMER")
                .requestMatchers("/api/sarpanch/**").hasRole("SARPANCH")
                .requestMatchers("/api/operator/**").hasRole("OPERATOR")
                .requestMatchers("/api/staff/**").hasRole("STAFF")
                .anyRequest().authenticated())
            .exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(
                (request, response, failure) -> response.sendError(401)))
            .logout(logout -> logout.logoutUrl("/api/login/logout")
                .logoutSuccessHandler((request, response, authentication) -> response.setStatus(204)));
        if (registrations.getIfAvailable() != null) {
            http.oauth2Login(oauth -> oauth
                .successHandler((request, response, authentication) -> {
                    boolean admin = Boolean.TRUE.equals(request.getSession().getAttribute(SessionService.ADMIN_PORTAL));
                    String portal = admin ? "/admin/login" : "/";
                    var identity = (OidcUser) authentication.getPrincipal();
                    if (!Boolean.TRUE.equals(identity.getEmailVerified()) || identity.getEmail() == null) {
                        reject(request, response, portal + "?google=failed");
                        return;
                    }
                    var profile = new GoogleProfile(identity.getSubject(), identity.getEmail(), identity.getFullName());
                    boolean authoritative = identity.getEmail().toLowerCase(Locale.ROOT).endsWith("@gmail.com")
                            || identity.getClaimAsString("hd") != null;
                    try {
                        var account = login.resolveGoogle(profile, authoritative, admin);
                        if (account.isPresent()) {
                            sessions.signIn(account.get(), request, response);
                            response.sendRedirect(account.get().homePath());
                            return;
                        }
                    } catch (ResponseStatusException conflict) {
                        reject(request, response, portal + (conflict.getStatusCode().value() == 423 ? "?google=suspended" : "?google=denied"));
                        return;
                    }
                    SecurityContextHolder.clearContext();
                    contexts.saveContext(SecurityContextHolder.createEmptyContext(), request, response);
                    if (admin) {
                        reject(request, response, portal + "?google=denied");
                        return;
                    }
                    // "Sign in" with a Google account that never registered: stop and say so, do not start a sign-up.
                    if (!"signup".equals(request.getSession().getAttribute(SessionService.GOOGLE_INTENT))) {
                        reject(request, response, portal + "?google=unregistered");
                        return;
                    }
                    request.getSession().setAttribute(SessionService.GOOGLE_PROFILE, profile);
                    response.sendRedirect("/?google=choose-role");
                })
                .failureHandler((request, response, failure) -> {
                    var session = request.getSession(false);
                    boolean admin = session != null && Boolean.TRUE.equals(session.getAttribute(SessionService.ADMIN_PORTAL));
                    reject(request, response, (admin ? "/admin/login" : "/") + "?google=failed");
                }));
        }
        return http.build();
    }

    private void reject(HttpServletRequest request, HttpServletResponse response, String destination) throws IOException {
        SecurityContextHolder.clearContext();
        if (request.getSession(false) != null) request.getSession().invalidate();
        response.sendRedirect(destination);
    }
}
