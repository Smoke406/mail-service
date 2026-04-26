package ru.diplom.pochta.user.dto;

public record UserProfileResponse(
        String username,
        String fullName,
        String email,
        String department
) {
}
