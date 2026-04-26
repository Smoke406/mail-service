package ru.diplom.pochta.mail.dto;

public record MailboxRobotSettingsResponse(
        Long id,
        String mailbox,
        boolean spamFilterEnabled,
        boolean autoReplyEnabled,
        String autoReplyText,
        boolean folderRulesEnabled,
        String folderRulesJson,
        boolean priorityRulesEnabled,
        String priorityRulesJson
) {
}
