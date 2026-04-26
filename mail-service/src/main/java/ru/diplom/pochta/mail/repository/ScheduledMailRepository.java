package ru.diplom.pochta.mail.repository;

import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.diplom.pochta.mail.entity.ScheduledMail;

public interface ScheduledMailRepository extends JpaRepository<ScheduledMail, Long> {

    List<ScheduledMail> findByStatusAndSendAtLessThanEqualOrderBySendAtAsc(String status, OffsetDateTime sendAt);

    List<ScheduledMail> findBySenderOrderBySendAtDesc(String sender);
}
