package ru.diplom.pochta.mail.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.diplom.pochta.mail.entity.MailboxAccess;

public interface MailboxAccessRepository extends JpaRepository<MailboxAccess, Long> {

    Optional<MailboxAccess> findByMailboxAndGrantee(String mailbox, String grantee);

    List<MailboxAccess> findByGrantee(String grantee);

    List<MailboxAccess> findByMailboxOrderByGranteeAsc(String mailbox);

    @Query("select a from MailboxAccess a where a.mailbox = a.grantee and (a.retentionArchiveAfterDays is not null or a.retentionPurgeAfterDays is not null) order by a.mailbox asc")
    List<MailboxAccess> findOwnerPoliciesWithRetention();
}
