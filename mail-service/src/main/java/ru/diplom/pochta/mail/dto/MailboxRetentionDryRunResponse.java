package ru.diplom.pochta.mail.dto;

public record MailboxRetentionDryRunResponse(
        String mailbox,
        Integer archiveAfterDays,
        Integer purgeAfterDays,
        long archiveCandidates,
        long purgeCandidates
) {
}
