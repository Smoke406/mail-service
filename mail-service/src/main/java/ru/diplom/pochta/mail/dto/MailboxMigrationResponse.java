package ru.diplom.pochta.mail.dto;

public record MailboxMigrationResponse(
        String sourceMailbox,
        String targetMailbox,
        int importedMessages
) {
}
