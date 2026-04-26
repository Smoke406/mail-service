package ru.diplom.pochta.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record UserProfileRequest(
        @NotBlank String username,
        @NotBlank String fullName,
        @NotBlank @Email String email,
        String department
) {
}
