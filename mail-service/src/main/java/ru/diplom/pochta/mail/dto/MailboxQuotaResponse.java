package ru.diplom.pochta.mail.dto;

public record MailboxQuotaResponse(
        String mailbox,
        Long quotaMessages,
        Long quotaBytes,
        long usedMessages,
        long usedBytes,
        Long remainingMessages,
        Long remainingBytes
) {
}
