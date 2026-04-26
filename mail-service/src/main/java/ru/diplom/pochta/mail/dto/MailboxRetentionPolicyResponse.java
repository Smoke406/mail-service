package ru.diplom.pochta.mail.dto;

import java.time.OffsetDateTime;

public record MailboxRetentionPolicyResponse(
        String mailbox,
        Integer archiveAfterDays,
        Integer purgeAfterDays,
        OffsetDateTime lastRunAt,
        Long lastArchivedCount,
        Long lastPurgedCount
) {
}
