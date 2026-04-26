package ru.diplom.pochta.mail.dto;

import java.util.List;
import java.util.Map;

public record MailboxUiStateResponse(
        Long id,
        String actor,
        String mailbox,
        List<String> customFolders,
        Map<String, MailboxUiMessageMetaDto> messageMetaByMessageId
) {
}
