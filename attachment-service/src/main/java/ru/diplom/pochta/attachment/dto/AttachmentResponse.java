package ru.diplom.pochta.attachment.dto;

import java.time.OffsetDateTime;

public record AttachmentResponse(
        Long id,
        String owner,
        String originalFilename,
        String contentType,
        Long sizeBytes,
        OffsetDateTime uploadedAt
) {
}
