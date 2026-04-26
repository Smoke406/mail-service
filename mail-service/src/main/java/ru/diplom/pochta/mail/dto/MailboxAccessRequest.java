package ru.diplom.pochta.mail.dto;

import jakarta.validation.constraints.NotBlank;

public record MailboxAccessRequest(
        @NotBlank String mailbox,
        @NotBlank String grantee,
        boolean canRead,
        boolean canSend,
        boolean canAdmin,
        String accessRole,
        Long quotaMessages,
        Long quotaBytes
) {
}
