package ru.diplom.pochta.auth.dto;

public record ValidateResponse(
        String username,
        boolean valid
) {
}
