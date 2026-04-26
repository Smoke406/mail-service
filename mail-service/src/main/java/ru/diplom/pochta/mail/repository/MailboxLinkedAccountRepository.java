package ru.diplom.pochta.mail.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.diplom.pochta.mail.entity.MailboxLinkedAccount;

public interface MailboxLinkedAccountRepository extends JpaRepository<MailboxLinkedAccount, Long> {

    List<MailboxLinkedAccount> findByMailboxOrderByIdAsc(String mailbox);

    Optional<MailboxLinkedAccount> findByIdAndMailbox(Long id, String mailbox);

    List<MailboxLinkedAccount> findTop20ByEnabledTrueAndNextSyncAtLessThanEqualOrderByNextSyncAtAsc(OffsetDateTime now);
}

