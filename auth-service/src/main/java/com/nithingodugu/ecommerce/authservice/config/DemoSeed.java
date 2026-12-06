package com.nithingodugu.ecommerce.authservice.config;

import com.nithingodugu.ecommerce.authservice.domain.entity.User;
import com.nithingodugu.ecommerce.authservice.domain.enums.UserRole;
import com.nithingodugu.ecommerce.authservice.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true")
public class DemoSeed {

    @Bean
    public CommandLineRunner seedAdmin(
            UserRepository users,
            PasswordEncoder encoder,
            @Value("${app.seed.admin-password}") String password
    ) {
        return args -> {
            if (password == null || password.length() < 12) {
                throw new IllegalArgumentException("Demo admin password must have at least 12 characters");
            }
            if (!users.existsByEmail("admin@example.test")) {
                users.save(new User("admin@example.test", encoder.encode(password), UserRole.ADMIN));
            }
        };
    }
}
