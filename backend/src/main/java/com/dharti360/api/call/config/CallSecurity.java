package com.dharti360.api.call.config;

import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

/** Exotel webhooks have no login session. The secret key in the URL protects them instead. */
@Configuration
public class CallSecurity {
    @Bean
    @Order(1)
    SecurityFilterChain exotelWebhooks(HttpSecurity http) throws Exception {
        return http.securityMatcher("/api/call/exotel/**")
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(
                        org.springframework.security.config.http.SessionCreationPolicy.STATELESS))
                .build();
    }
}
