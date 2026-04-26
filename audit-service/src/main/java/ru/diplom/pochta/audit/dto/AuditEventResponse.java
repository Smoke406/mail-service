package ru.diplom.pochta.audit.dto;

import java.time.OffsetDateTime;

public record AuditEventResponse(
        Long id,
        String eventType,
        String actor,
        String target,
        String payload,
        OffsetDateTime createdAt
) {
}
