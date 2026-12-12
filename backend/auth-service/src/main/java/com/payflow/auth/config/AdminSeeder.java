package com.payflow.auth.config;

import com.payflow.auth.domain.Role;
import com.payflow.auth.domain.User;
import com.payflow.auth.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

/**
 * Cria o administrador inicial (RN-03: ADMIN não se cadastra pelo endpoint público).
 * A senha vem de variável de ambiente — nunca hardcoded em migração SQL.
 */
@Component
public class AdminSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuthProperties properties;
    private final Clock clock;

    public AdminSeeder(UserRepository users, PasswordEncoder passwordEncoder, AuthProperties properties, Clock clock) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        AuthProperties.Admin admin = properties.admin();
        String email = User.normalizeEmail(admin.email());
        if (users.existsByEmail(email)) {
            return;
        }
        users.save(User.create(admin.name(), email, passwordEncoder.encode(admin.password()), Role.ADMIN, clock.instant()));
        log.info("Administrador inicial criado: {}", email);
    }
}
