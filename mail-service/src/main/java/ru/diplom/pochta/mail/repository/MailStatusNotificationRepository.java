package ru.diplom.pochta.mail.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.diplom.pochta.mail.entity.MailStatusNotification;

public interface MailStatusNotificationRepository extends JpaRepository<MailStatusNotification, Long> {

    List<MailStatusNotification> findBySenderOrderByHappenedAtDesc(String sender);
}
