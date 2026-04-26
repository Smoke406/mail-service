package ru.diplom.pochta.mail.dto;

import jakarta.validation.constraints.NotBlank;

public record MailboxRetentionPolicyUpdateRequest(
        @NotBlank String mailbox,
        Integer archiveAfterDays,
        Integer purgeAfterDays
) {
}
