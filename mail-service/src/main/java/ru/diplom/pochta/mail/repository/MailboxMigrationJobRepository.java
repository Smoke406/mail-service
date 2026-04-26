package ru.diplom.pochta.mail.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.diplom.pochta.mail.entity.MailboxMigrationJob;

public interface MailboxMigrationJobRepository extends JpaRepository<MailboxMigrationJob, Long> {

    List<MailboxMigrationJob> findTop20ByStatusInOrderByCreatedAtAsc(List<String> statuses);
}
