package ru.diplom.pochta.mail.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.diplom.pochta.mail.entity.MailboxGroup;

public interface MailboxGroupRepository extends JpaRepository<MailboxGroup, Long> {

    Optional<MailboxGroup> findByMailboxAndGroupName(String mailbox, String groupName);

    List<MailboxGroup> findByMailboxOrderByGroupNameAsc(String mailbox);
}
