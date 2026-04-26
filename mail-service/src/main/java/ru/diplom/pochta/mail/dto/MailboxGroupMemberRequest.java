package ru.diplom.pochta.mail.dto;

import jakarta.validation.constraints.NotBlank;

public record MailboxGroupMemberRequest(
        @NotBlank String mailbox,
        @NotBlank String groupName,
        @NotBlank String memberMailbox
) {
}
