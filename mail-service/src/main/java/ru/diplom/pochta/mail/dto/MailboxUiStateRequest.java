package ru.diplom.pochta.mail.dto;

import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.Map;

public record MailboxUiStateRequest(
        @NotBlank String mailbox,
        List<String> customFolders,
        Map<String, MailboxUiMessageMetaDto> messageMetaByMessageId
) {
}
