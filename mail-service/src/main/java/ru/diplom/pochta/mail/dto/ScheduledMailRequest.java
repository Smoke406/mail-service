package ru.diplom.pochta.mail.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.OffsetDateTime;

public record ScheduledMailRequest(
        @NotBlank String actor,
        @NotBlank String sender,
        @NotBlank String recipient,
        String cc,
        String bcc,
        @NotBlank String subject,
        @NotBlank String body,
        @NotNull @Future OffsetDateTime sendAt,
        Integer repeatMinutes,
        Integer repeats
) {
}
