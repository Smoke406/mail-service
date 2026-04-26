package ru.diplom.pochta.mail.dto;

import java.util.List;

public record MailboxPolicyResponse(
        String mailbox,
        String actor,
        boolean owner,
        boolean canRead,
        boolean canSend,
        boolean canAdmin,
        List<String> matchedDirectRoles,
        List<String> matchedGroups,
        String decision
) {
}
