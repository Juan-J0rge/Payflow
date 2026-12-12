package com.payflow.auth.web.dto;

import com.payflow.auth.domain.Role;
import com.payflow.auth.domain.User;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank(message = "Informe seu nome.")
            @Size(min = 3, max = 120, message = "O nome deve ter entre 3 e 120 caracteres.")
            String fullName,
            @NotBlank(message = "Informe o e-mail.")
            @Email(message = "E-mail inválido.")
            @Size(max = 160, message = "E-mail muito longo.")
            String email,
            @NotBlank(message = "Informe a senha.")
            // 72 é o limite do BCrypt: bytes além disso seriam ignorados silenciosamente.
            @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{8,72}$",
                    message = "A senha deve ter de 8 a 72 caracteres, com pelo menos uma letra e um número.")
            String password) {
    }

    public record LoginRequest(
            @NotBlank(message = "Informe o e-mail.") String email,
            @NotBlank(message = "Informe a senha.") String password) {
    }

    public record UserResponse(UUID id, String fullName, String email, Role role, Instant createdAt) {
        public static UserResponse from(User u) {
            return new UserResponse(u.getId(), u.getFullName(), u.getEmail(), u.getRole(), u.getCreatedAt());
        }
    }

    public record TokenResponse(String accessToken, String tokenType, long expiresIn, UserResponse user) {
    }
}
