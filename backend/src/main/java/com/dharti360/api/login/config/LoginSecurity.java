package com.dharti360.api.login.config;

import com.dharti360.api.login.model.GoogleProfile;
import com.dharti360.api.login.service.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;

@Configuration
public class LoginSecurity {
    @Bean
    PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(12); }

    @Bean
    SecurityContextRepository securityContexts() { return new HttpSessionSecurityContextRepository(); }

    @Bean
    SecurityFilterChain security(HttpSecurity http, SecurityContextRepository contexts,
                                 ObjectProvider<ClientRegistrationRepository> registrations,
                                 LoginService login, SessionService sessions) throws Exception {
        http.securityContext(config -> config.securityContextRepository(contexts))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/health", "/api/login/csrf", "/api/login/options",
                        "/api/login/password", "/api/login/register", "/api/login/google-profile",
                        "/oauth2/**", "/login/oauth2/**", "/error").permitAll()
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .anyRequest().authenticated())
            .exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(
                (request, response, failure) -> response.sendError(401)))
            .logout(logout -> logout.logoutUrl("/api/login/logout")
                .logoutSuccessHandler((request, response, authentication) -> response.setStatus(204)));
        if (registrations.getIfAvailable() != null) {
            http.oauth2Login(oauth -> oauth
                .successHandler((request, response, authentication) -> {
                    var identity = (OidcUser) authentication.getPrincipal();
                    if (!Boolean.TRUE.equals(identity.getEmailVerified()) || identity.getEmail() == null) {
                        request.getSession().invalidate();
                        SecurityContextHolder.clearContext();
                        response.sendRedirect("/?google=failed");
                        return;
                    }
                    var account = login.findGoogleAccount(identity.getSubject());
                    if (account.isPresent()) {
                        sessions.signIn(account.get(), request, response);
                        response.sendRedirect("/");
                        return;
                    }
                    SecurityContextHolder.clearContext();
                    contexts.saveContext(SecurityContextHolder.createEmptyContext(), request, response);
                    if (login.emailExists(identity.getEmail())) {
                        request.getSession().invalidate();
                        response.sendRedirect("/?google=exists");
                        return;
                    }
                    request.getSession().setAttribute(SessionService.GOOGLE_PROFILE,
                        new GoogleProfile(identity.getSubject(), identity.getEmail(), identity.getFullName()));
                    response.sendRedirect("/?google=choose-role");
                })
                .failureHandler((request, response, failure) -> response.sendRedirect("/?google=failed")));
        }
        return http.build();
    }
}
