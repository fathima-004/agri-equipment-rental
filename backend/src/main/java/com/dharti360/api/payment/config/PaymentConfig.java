package com.dharti360.api.payment.config;

import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/** Provider webhooks carry no session or CSRF token; their HMAC signature is checked in PaymentService instead. */
@Configuration
@EnableScheduling
public class PaymentConfig {
    @Bean
    @Order(2)
    SecurityFilterChain paymentWebhooks(HttpSecurity http) throws Exception {
        return http.securityMatcher("/api/payments/webhooks/**")
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .build();
    }
}
