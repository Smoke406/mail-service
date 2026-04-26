package ru.diplom.pochta.mail.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record MailboxImportRequest(
        @NotBlank String actor,
        @NotBlank String mailbox,
        @NotNull @Valid List<MailboxImportMessage> messages
) {
}
