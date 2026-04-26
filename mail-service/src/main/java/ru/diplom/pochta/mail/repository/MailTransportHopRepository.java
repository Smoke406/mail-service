package ru.diplom.pochta.mail.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.diplom.pochta.mail.entity.MailTransportHop;

public interface MailTransportHopRepository extends JpaRepository<MailTransportHop, Long> {

    List<MailTransportHop> findTop100ByStatusInAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
            List<String> statuses,
            OffsetDateTime nextAttemptAt
    );

    List<MailTransportHop> findByMailIdOrderByHopIndexAsc(Long mailId);

    Optional<MailTransportHop> findByMailIdAndHopIndex(Long mailId, Integer hopIndex);

    Optional<MailTransportHop> findFirstByMailIdAndStatusOrderByHopIndexAsc(Long mailId, String status);
}

