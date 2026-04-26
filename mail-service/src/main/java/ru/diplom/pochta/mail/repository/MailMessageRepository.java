package ru.diplom.pochta.mail.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.diplom.pochta.mail.entity.MailMessage;

public interface MailMessageRepository extends JpaRepository<MailMessage, Long> {

    List<MailMessage> findByRecipientOrderByCreatedAtDesc(String recipient);
    List<MailMessage> findByRecipientAndStatusNotOrderByCreatedAtDesc(String recipient, String status);

    List<MailMessage> findBySenderOrderByCreatedAtDesc(String sender);
    List<MailMessage> findBySenderAndStatusNotOrderByCreatedAtDesc(String sender, String status);

    List<MailMessage> findBySenderAndStatusOrderByCreatedAtDesc(String sender, String status);

    Optional<MailMessage> findByIdAndRecipient(Long id, String recipient);

    long countByRecipient(String recipient);

    @Query("select coalesce(sum(m.sizeBytes), 0) from MailMessage m where m.recipient = :recipient")
    long sumSizeBytesByRecipient(String recipient);

    List<MailMessage> findTop200ByRecipientAndRetentionArchivedFalseAndStatusNotInAndCreatedAtLessThanEqualOrderByCreatedAtAsc(
            String recipient,
            List<String> statuses,
            OffsetDateTime createdAt
    );

    List<MailMessage> findTop200ByRecipientAndRetentionArchivedTrueAndCreatedAtLessThanEqualOrderByCreatedAtAsc(
            String recipient,
            OffsetDateTime createdAt
    );

    long countByRecipientAndRetentionArchivedFalseAndStatusNotInAndCreatedAtLessThanEqual(
            String recipient,
            List<String> statuses,
            OffsetDateTime createdAt
    );

    long countByRecipientAndRetentionArchivedTrueAndCreatedAtLessThanEqual(
            String recipient,
            OffsetDateTime createdAt
    );
}
