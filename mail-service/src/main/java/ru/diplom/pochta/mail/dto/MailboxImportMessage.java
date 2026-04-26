package ru.diplom.pochta.mail.dto;

import jakarta.validation.constraints.NotBlank;
import java.time.OffsetDateTime;
import java.util.List;

public record MailboxImportMessage(
        @NotBlank String sender,
        @NotBlank String recipient,
        String cc,
        String bcc,
        @NotBlank String subject,
        @NotBlank String body,
        String status,
        String priority,
        boolean deliveryReceiptRequested,
        boolean readReceiptRequested,
        boolean replyRequired,
        boolean pgpSigned,
        boolean pgpEncrypted,
        OffsetDateTime createdAt,
        OffsetDateTime deliveredAt,
        OffsetDateTime readAt,
        List<Long> attachmentIds,
        Long replyToMessageId,
        Long forwardOfMessageId
) {
}
