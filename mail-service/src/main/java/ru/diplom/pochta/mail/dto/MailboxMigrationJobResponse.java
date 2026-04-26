package ru.diplom.pochta.mail.dto;

import java.time.OffsetDateTime;

public record MailboxMigrationJobResponse(
        Long id,
        String jobType,
        String actor,
        String sourceMailbox,
        String targetMailbox,
        String status,
        String currentStep,
        Integer processedCount,
        Integer totalCount,
        Integer importedCount,
        Integer attemptCount,
        Integer maxAttempts,
        OffsetDateTime nextRunAt,
        OffsetDateTime lastAttemptAt,
        String errorMessage,
        String lastErrorStep,
        String lastErrorDetails,
        String diagnosticsJson,
        OffsetDateTime createdAt,
        OffsetDateTime startedAt,
        OffsetDateTime finishedAt
) {
}
