package ru.diplom.pochta.protocol.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "protocol.gateway")
public record ProtocolGatewayProperties(
        String bindHost,
        int smtpPort,
        int pop3Port,
        int imapPort,
        int lmtpPort,
        int smtpTlsPort,
        int pop3TlsPort,
        int imapTlsPort,
        int lmtpTlsPort,
        boolean starttlsEnabled,
        boolean implicitTlsEnabled,
        boolean requireTlsForAuth,
        String tlsKeystorePath,
        String tlsKeystorePassword,
        String tlsKeystoreType,
        String apiBaseUrl
) {
}
