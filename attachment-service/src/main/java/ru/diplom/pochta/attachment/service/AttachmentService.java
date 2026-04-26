package ru.diplom.pochta.attachment.service;

import io.minio.GetObjectArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import java.io.InputStream;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import ru.diplom.pochta.attachment.dto.AttachmentResponse;
import ru.diplom.pochta.attachment.entity.AttachmentMetadata;
import ru.diplom.pochta.attachment.repository.AttachmentMetadataRepository;

@Service
public class AttachmentService {

    private final MinioClient minioClient;
    private final AttachmentMetadataRepository metadataRepository;
    private final AttachmentValidationService attachmentValidationService;
    private final String bucket;

    public AttachmentService(
            MinioClient minioClient,
            AttachmentMetadataRepository metadataRepository,
            AttachmentValidationService attachmentValidationService,
            @Value("${app.minio.bucket}") String bucket
    ) {
        this.minioClient = minioClient;
        this.metadataRepository = metadataRepository;
        this.attachmentValidationService = attachmentValidationService;
        this.bucket = bucket;
    }

    public AttachmentResponse upload(String owner, MultipartFile file) throws Exception {
        attachmentValidationService.validate(owner, file);
        String objectName = UUID.randomUUID() + "-" + file.getOriginalFilename();
        String contentType = file.getContentType() == null ? MediaType.APPLICATION_OCTET_STREAM_VALUE : file.getContentType();

        try (InputStream stream = file.getInputStream()) {
            minioClient.putObject(
                    PutObjectArgs.builder()
                            .bucket(bucket)
                            .object(objectName)
                            .stream(stream, file.getSize(), -1)
                            .contentType(contentType)
                            .build()
            );
        }

        AttachmentMetadata metadata = new AttachmentMetadata();
        metadata.setOwner(owner);
        metadata.setOriginalFilename(file.getOriginalFilename() == null ? "file.bin" : file.getOriginalFilename());
        metadata.setObjectName(objectName);
        metadata.setContentType(contentType);
        metadata.setSizeBytes(file.getSize());
        metadata.setUploadedAt(OffsetDateTime.now());

        return toResponse(metadataRepository.save(metadata));
    }

    public DownloadedFile download(Long id) throws Exception {
        AttachmentMetadata metadata = metadataRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Attachment not found"));

        try (InputStream objectStream = minioClient.getObject(
                GetObjectArgs.builder()
                        .bucket(bucket)
                        .object(metadata.getObjectName())
                        .build()
        )) {
            return new DownloadedFile(metadata.getOriginalFilename(), metadata.getContentType(), objectStream.readAllBytes());
        }
    }

    private AttachmentResponse toResponse(AttachmentMetadata metadata) {
        return new AttachmentResponse(
                metadata.getId(),
                metadata.getOwner(),
                metadata.getOriginalFilename(),
                metadata.getContentType(),
                metadata.getSizeBytes(),
                metadata.getUploadedAt()
        );
    }

    public record DownloadedFile(String filename, String contentType, byte[] bytes) {
    }
}
