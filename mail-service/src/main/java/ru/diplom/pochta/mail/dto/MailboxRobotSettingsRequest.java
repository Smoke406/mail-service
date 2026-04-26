package ru.diplom.pochta.mail.dto;

import jakarta.validation.constraints.NotBlank;

public record MailboxRobotSettingsRequest(
        @NotBlank String mailbox,
        boolean spamFilterEnabled,
        boolean autoReplyEnabled,
        String autoReplyText,
        boolean folderRulesEnabled,
        String folderRulesJson,
        boolean priorityRulesEnabled,
        String priorityRulesJson
) {
}
