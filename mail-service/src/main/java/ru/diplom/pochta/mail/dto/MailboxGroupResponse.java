package ru.diplom.pochta.mail.dto;

import java.util.List;

public record MailboxGroupResponse(
        Long id,
        String mailbox,
        String groupName,
        boolean canRead,
        boolean canSend,
        boolean canAdmin,
        String accessRole,
        List<String> members
) {
}
