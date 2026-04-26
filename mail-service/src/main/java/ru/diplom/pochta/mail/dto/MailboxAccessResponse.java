package ru.diplom.pochta.mail.dto;

public record MailboxAccessResponse(
        Long id,
        String mailbox,
        String grantee,
        boolean canRead,
        boolean canSend,
        boolean canAdmin,
        String accessRole,
        Long quotaMessages,
        Long quotaBytes
) {
}
