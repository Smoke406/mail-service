package ru.diplom.pochta.auth.dto;

public record AuthResponse(
        String accessToken,
        String tokenType,
        long expiresInSeconds,
        String username,
        String email,
        String provider
) {
}
