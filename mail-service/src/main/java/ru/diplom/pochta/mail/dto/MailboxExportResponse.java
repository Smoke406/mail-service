package ru.diplom.pochta.mail.dto;

import java.util.List;

public record MailboxExportResponse(
        String mailbox,
        List<MailMessageResponse> messages
) {
}
