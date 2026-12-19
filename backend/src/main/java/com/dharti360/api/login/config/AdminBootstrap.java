package com.dharti360.api.login.config;

import com.dharti360.api.login.model.*;
import com.dharti360.api.login.repository.UserRepository;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;
import java.util.Locale;

@Configuration
public class AdminBootstrap {
    @Bean
    ApplicationRunner provisionAdmin(UserRepository users,
            @Value("${DHARTI_ADMIN_EMAIL:}") String email) {
        return args -> {
            if (email.isBlank()) return;
            String normalized = email.strip().toLowerCase(Locale.ROOT);
            var existing = users.findByEmail(normalized);
            if (existing.isPresent()) {
                if (existing.get().getRole() != Role.ADMIN) throw new IllegalStateException("Admin email already belongs to another role.");
                return;
            }
            users.save(new UserAccount("Administrator", normalized, null, Role.ADMIN));
        };
    }
}
