package ru.diplom.pochta.attachment.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.diplom.pochta.attachment.entity.AttachmentMetadata;

public interface AttachmentMetadataRepository extends JpaRepository<AttachmentMetadata, Long> {
}
