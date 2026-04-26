package ru.diplom.pochta.mail.dto;

import java.util.List;

public record SharedMailboxResponse(
        String mailbox,
        boolean canRead,
        boolean canSend,
        boolean canAdmin,
        List<String> sources
) {
}
