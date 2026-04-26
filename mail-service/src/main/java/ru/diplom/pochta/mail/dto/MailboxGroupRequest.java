package ru.diplom.pochta.mail.dto;

import jakarta.validation.constraints.NotBlank;

public record MailboxGroupRequest(
        @NotBlank String mailbox,
        @NotBlank String groupName,
        boolean canRead,
        boolean canSend,
        boolean canAdmin,
        String accessRole
) {
}
