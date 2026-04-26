package ru.diplom.pochta.mail.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record LinkedMailboxAccountRequest(
        Long id,
        @NotBlank String mailbox,
        @NotBlank String sourceHost,
        @Min(1) @Max(65535) int sourcePort,
        boolean useTls,
        boolean allowInsecureTls,
        @NotBlank String username,
        @NotBlank String password,
        String folder,
        @Min(1) @Max(5000) Integer syncLimit,
        @Min(1) @Max(1440) Integer syncIntervalMinutes,
        Boolean enabled
) {
}

