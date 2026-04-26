package ru.diplom.pochta.mail.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.diplom.pochta.mail.entity.MailAutoReplyLog;

public interface MailAutoReplyLogRepository extends JpaRepository<MailAutoReplyLog, Long> {
    Optional<MailAutoReplyLog> findByMailboxAndPeerMailbox(String mailbox, String peerMailbox);
}
