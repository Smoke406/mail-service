package ru.diplom.pochta.mail.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LinkedAccountSecretServiceTest {

    @Test
    void encryptDecryptRoundTripWorks() {
        LinkedAccountSecretService service = new LinkedAccountSecretService("test-secret");
        service.init();

        String encrypted = service.encrypt("Password123!");

        assertNotEquals("Password123!", encrypted);
        assertTrue(service.isEncrypted(encrypted));
        assertEquals("Password123!", service.decrypt(encrypted));
    }

    @Test
    void legacyPlaintextValueStillReadable() {
        LinkedAccountSecretService service = new LinkedAccountSecretService("test-secret");
        service.init();

        assertEquals("legacy-password", service.decrypt("legacy-password"));
    }
}
