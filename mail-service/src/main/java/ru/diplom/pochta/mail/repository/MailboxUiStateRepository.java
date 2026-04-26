package ru.diplom.pochta.mail.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.diplom.pochta.mail.entity.MailboxUiState;

public interface MailboxUiStateRepository extends JpaRepository<MailboxUiState, Long> {
    Optional<MailboxUiState> findByActorAndMailbox(String actor, String mailbox);
}
