package com.api.auth.service.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Email @Size(max = 254) String email,
        // BCrypt considera no máximo 72 bytes
        @NotBlank @Size(min = 8, max = 72) String password) {
}
