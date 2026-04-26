package ru.diplom.pochta.mail.dto;

import jakarta.validation.constraints.NotBlank;

public record MailboxQuotaUpdateRequest(
        @NotBlank String mailbox,
        Long quotaMessages,
        Long quotaBytes
) {
}
