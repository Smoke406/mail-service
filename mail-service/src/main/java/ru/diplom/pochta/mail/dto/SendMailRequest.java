package ru.diplom.pochta.mail.dto;

import jakarta.validation.constraints.NotBlank;
import java.time.OffsetDateTime;
import java.util.List;

public record SendMailRequest(
        String actor,
        @NotBlank String sender,
        @NotBlank String recipient,
        String cc,
        String bcc,
        @NotBlank String subject,
        @NotBlank String body,
        List<Long> attachmentIds,
        Long replyToMessageId,
        Long forwardOfMessageId,
        String priority,
        boolean deliveryReceiptRequested,
        boolean readReceiptRequested,
        boolean replyRequired,
        boolean pgpSignRequested,
        boolean pgpEncryptRequested,
        boolean saveAsDraft,
        OffsetDateTime sendAt,
        List<String> transportRoute
) {
}
