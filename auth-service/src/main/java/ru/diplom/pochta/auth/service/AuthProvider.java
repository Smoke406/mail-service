package ru.diplom.pochta.auth.service;

import java.util.Locale;

public enum AuthProvider {
    AUTO,
    LOCAL,
    LDAP,
    OIDC,
    SAML;

    public static AuthProvider fromRaw(String raw) {
        if (raw == null || raw.isBlank()) {
            return AUTO;
        }
        try {
            return AuthProvider.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unknown auth provider");
        }
    }
}
