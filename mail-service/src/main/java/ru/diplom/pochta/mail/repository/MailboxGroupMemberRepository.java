package ru.diplom.pochta.mail.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.diplom.pochta.mail.entity.MailboxGroupMember;

public interface MailboxGroupMemberRepository extends JpaRepository<MailboxGroupMember, Long> {

    List<MailboxGroupMember> findByGroupId(Long groupId);
    List<MailboxGroupMember> findByMemberMailbox(String memberMailbox);

    Optional<MailboxGroupMember> findByGroupIdAndMemberMailbox(Long groupId, String memberMailbox);

    boolean existsByGroupIdAndMemberMailbox(Long groupId, String memberMailbox);

    void deleteByGroupId(Long groupId);
}
