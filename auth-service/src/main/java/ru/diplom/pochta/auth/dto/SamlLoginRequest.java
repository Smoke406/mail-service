package ru.diplom.pochta.auth.dto;

import jakarta.validation.constraints.NotBlank;

public record SamlLoginRequest(
        @NotBlank String samlResponse
) {
}
