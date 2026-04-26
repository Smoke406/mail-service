package ru.diplom.pochta.mail.dto;

import java.time.OffsetDateTime;

public record LinkedMailboxAccountResponse(
        Long id,
        String mailbox,
        String sourceHost,
        int sourcePort,
        boolean useTls,
        boolean allowInsecureTls,
        String username,
        String folder,
        Integer syncLimit,
        Integer syncIntervalMinutes,
        boolean enabled,
        OffsetDateTime lastSyncAt,
        String lastError,
        Integer lastImportedCount,
        OffsetDateTime nextSyncAt
) {
}

