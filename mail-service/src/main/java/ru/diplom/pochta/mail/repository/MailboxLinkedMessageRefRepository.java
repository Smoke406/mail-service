package ru.diplom.pochta.mail.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.diplom.pochta.mail.entity.MailboxLinkedMessageRef;

public interface MailboxLinkedMessageRefRepository extends JpaRepository<MailboxLinkedMessageRef, Long> {

    boolean existsByAccountIdAndExternalMessageId(Long accountId, String externalMessageId);

    void deleteByMailMessageId(Long mailMessageId);
}
