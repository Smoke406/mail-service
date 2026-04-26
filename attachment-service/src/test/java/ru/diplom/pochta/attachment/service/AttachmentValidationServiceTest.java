package ru.diplom.pochta.attachment.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class AttachmentValidationServiceTest {

    @Test
    void blocksDangerousExtensions() {
        AttachmentValidationService service = new AttachmentValidationService("exe,bat,ps1", 180);

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "script.ps1",
                "text/plain",
                "Write-Host hi".getBytes()
        );

        assertThrows(IllegalArgumentException.class, () -> service.validate("demo1@mail.local", file));
    }

    @Test
    void acceptsSafeFiles() {
        AttachmentValidationService service = new AttachmentValidationService("exe,bat,ps1", 180);

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "report.pdf",
                "application/pdf",
                "pdf".getBytes()
        );

        assertDoesNotThrow(() -> service.validate("demo1@mail.local", file));
    }
}
