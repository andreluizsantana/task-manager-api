package com.project.taskhub.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;

public record RegisterUserRequestDTO(
        @NotBlank(message = "Nome obrigatório.") @Size(max = 120) String name,
        @NotBlank(message = "Email obrigatório.")
                @Email(message = "Email inválido.")
                @Size(max = 254)
                String email,
        @NotBlank(message = "Senha obrigatória.") @Size(min = 8, max = 72) String password) {
    @AssertTrue(message = "Senha excede 72 bytes.")
    @JsonIgnore
    public boolean isPasswordWithinLimit() {
        return password == null || password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }
}
