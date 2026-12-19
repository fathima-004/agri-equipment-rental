package com.dharti360.api.login.config;

import com.dharti360.api.login.model.*;
import com.dharti360.api.login.repository.UserRepository;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import java.util.Locale;

@Configuration
public class AdminBootstrap {
    @Bean
    ApplicationRunner provisionAdmin(UserRepository users, PasswordEncoder encoder,
            @Value("${DHARTI_ADMIN_EMAIL:}") String email, @Value("${DHARTI_ADMIN_PASSWORD:}") String password) {
        return args -> {
            if (email.isBlank() && password.isBlank()) return;
            if (email.isBlank() || password.length() < 12 || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
                throw new IllegalStateException("Set an admin email and password of at least 12 characters, max 72 bytes.");
            }
            String normalized = email.strip().toLowerCase(Locale.ROOT);
            var existing = users.findByEmail(normalized);
            if (existing.isPresent()) {
                if (existing.get().getRole() != Role.ADMIN) throw new IllegalStateException("Admin email already belongs to another role.");
                return;
            }
            users.save(new UserAccount("Administrator", normalized, encoder.encode(password), null, Role.ADMIN));
        };
    }
}
