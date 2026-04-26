package ru.diplom.pochta.mail.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record ImapToImapMigrationRequest(
        @NotBlank String actor,
        @NotBlank String sourceHost,
        @Min(1) @Max(65535) int sourcePort,
        boolean sourceUseTls,
        boolean sourceAllowInsecureTls,
        @NotBlank String sourceUsername,
        @NotBlank String sourcePassword,
        String sourceFolder,
        @NotBlank String targetHost,
        @Min(1) @Max(65535) int targetPort,
        boolean targetUseTls,
        boolean targetAllowInsecureTls,
        @NotBlank String targetUsername,
        @NotBlank String targetPassword,
        String targetFolder,
        @Min(1) @Max(5000) Integer limit
) {
}
