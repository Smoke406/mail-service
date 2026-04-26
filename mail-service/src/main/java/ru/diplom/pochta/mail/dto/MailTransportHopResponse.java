package ru.diplom.pochta.mail.dto;

import java.time.OffsetDateTime;

public record MailTransportHopResponse(
        Long id,
        Long mailId,
        Integer hopIndex,
        Integer totalHops,
        String nodeName,
        String status,
        Integer attempts,
        Integer maxAttempts,
        OffsetDateTime nextAttemptAt,
        String lastError,
        OffsetDateTime createdAt,
        OffsetDateTime startedAt,
        OffsetDateTime completedAt
) {
}

