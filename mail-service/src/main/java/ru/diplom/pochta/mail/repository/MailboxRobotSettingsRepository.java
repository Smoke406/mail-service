package ru.diplom.pochta.mail.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.diplom.pochta.mail.entity.MailboxRobotSettings;

public interface MailboxRobotSettingsRepository extends JpaRepository<MailboxRobotSettings, Long> {
    Optional<MailboxRobotSettings> findByMailbox(String mailbox);
}
