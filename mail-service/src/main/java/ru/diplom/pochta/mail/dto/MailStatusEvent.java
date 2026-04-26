package ru.diplom.pochta.mail.dto;

import java.time.OffsetDateTime;

public record MailStatusEvent(
        Long mailId,
        String sender,
        String recipient,
        String status,
        OffsetDateTime happenedAt
) {
}
