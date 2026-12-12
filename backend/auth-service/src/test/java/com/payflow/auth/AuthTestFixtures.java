package com.payflow.auth;

import com.payflow.auth.config.AuthProperties;
import com.payflow.auth.domain.Role;
import com.payflow.auth.domain.User;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

public final class AuthTestFixtures {

    private AuthTestFixtures() {
    }

    public static AuthProperties properties(Path keyFile) {
        return new AuthProperties("payflow-auth-service", Duration.ofMinutes(15), Duration.ofDays(7),
                keyFile.toString(), false, 5, Duration.ofMinutes(15),
                new AuthProperties.Admin("admin@payflow.local", "Admin@12345", "Admin"));
    }

    public static User user(String email, String passwordHash) {
        User user = User.create("Ana Souza", email, passwordHash, Role.USER, Instant.now());
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        return user;
    }
}
