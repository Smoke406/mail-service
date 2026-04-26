package ru.diplom.pochta.mail.dto;

import jakarta.validation.constraints.NotBlank;

public record MailboxMigrationRequest(
        @NotBlank String actor,
        @NotBlank String sourceMailbox,
        @NotBlank String targetMailbox
) {
}
