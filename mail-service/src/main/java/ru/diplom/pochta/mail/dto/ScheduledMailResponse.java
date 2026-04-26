package ru.diplom.pochta.mail.dto;

import java.time.OffsetDateTime;

public record ScheduledMailResponse(
        Long id,
        String sender,
        String recipient,
        String subject,
        OffsetDateTime sendAt,
        Integer repeatMinutes,
        Integer remainingRepeats,
        String status
) {
}
