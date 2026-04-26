package ru.diplom.pochta.notification.dto;

import java.time.OffsetDateTime;

public record MailSentEvent(
        Long mailId,
        String sender,
        String recipient,
        String subject,
        OffsetDateTime sentAt
) {
}
