package ru.diplom.pochta.mail.dto;

public record MailboxUiMessageMetaDto(
        Boolean starred,
        Boolean forceUnread,
        String folder,
        Boolean deleted
) {
}
