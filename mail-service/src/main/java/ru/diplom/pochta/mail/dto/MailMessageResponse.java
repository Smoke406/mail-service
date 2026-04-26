package ru.diplom.pochta.mail.dto;

import java.time.OffsetDateTime;
import java.util.List;

public record MailMessageResponse(
        Long id,
        String sender,
        String recipient,
        String cc,
        String bcc,
        String subject,
        String body,
        boolean bodyCompressed,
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
