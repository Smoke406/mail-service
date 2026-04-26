package ru.diplom.pochta.auth.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;
import ru.diplom.pochta.auth.entity.AuthUser;
import ru.diplom.pochta.auth.repository.AuthUserRepository;

@Configuration
public class SeedUsersInitializer {

    private static final Logger log = LoggerFactory.getLogger(SeedUsersInitializer.class);

    @Bean
    public ApplicationRunner seedUsersRunner(
            AuthUserRepository authUserRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.seed-users.enabled:true}") boolean enabled,
            @Value("${app.seed-users.raw:demo1|demo1@mail.local|Password123;demo2|demo2@mail.local|Password123;demo3|demo3@mail.local|Password123}") String rawUsers
    ) {
        return args -> {
            if (!enabled) {
                return;
            }

            String[] entries = rawUsers.split(";");
            for (String entry : entries) {
                String[] parts = entry.split("\\|");
                if (parts.length != 3) {
                    log.warn("Skip invalid seed-user entry: {}", entry);
                    continue;
                }

                String username = parts[0].trim();
                String email = parts[1].trim();
                String password = parts[2].trim();

                if (username.isBlank() || email.isBlank() || password.isBlank()) {
                    log.warn("Skip blank seed-user entry: {}", entry);
                    continue;
                }

                if (authUserRepository.existsByUsername(username) || authUserRepository.existsByEmail(email)) {
                    continue;
                }

                AuthUser user = new AuthUser();
                user.setUsername(username);
                user.setEmail(email);
                user.setPasswordHash(passwordEncoder.encode(password));
                authUserRepository.save(user);
                log.info("Created seed user '{}'", username);
            }
        };
    }
}
