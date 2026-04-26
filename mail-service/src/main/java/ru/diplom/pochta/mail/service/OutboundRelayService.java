package ru.diplom.pochta.mail.service;

import jakarta.mail.Authenticator;
import jakarta.mail.MessagingException;
import jakarta.mail.Message;
import jakarta.mail.PasswordAuthentication;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class OutboundRelayService {
    private static final Logger log = LoggerFactory.getLogger(OutboundRelayService.class);

    private final boolean enabled;
    private final Set<String> localDomains;
    private final String host;
    private final int port;
    private final boolean auth;
    private final String username;
    private final String password;
    private final boolean startTls;
    private final boolean startTlsRequired;
    private final boolean ssl;
    private final boolean allowInsecureTls;
    private final String fromOverride;
    private final int connectionTimeoutMs;
    private final int readTimeoutMs;
    private final int writeTimeoutMs;
    private final boolean debug;
    private final boolean effectiveSsl;
    private final boolean effectiveStartTls;

    public OutboundRelayService(
            @Value("${mail.outbound.enabled:false}") boolean enabled,
            @Value("${mail.outbound.local-domains:mail.local,localhost}") String localDomains,
            @Value("${mail.outbound.smtp.host:}") String host,
            @Value("${mail.outbound.smtp.port:587}") int port,
            @Value("${mail.outbound.smtp.auth:true}") boolean auth,
            @Value("${mail.outbound.smtp.username:}") String username,
            @Value("${mail.outbound.smtp.password:}") String password,
            @Value("${mail.outbound.smtp.starttls:true}") boolean startTls,
            @Value("${mail.outbound.smtp.starttls-required:false}") boolean startTlsRequired,
            @Value("${mail.outbound.smtp.ssl:false}") boolean ssl,
            @Value("${mail.outbound.smtp.allow-insecure-tls:false}") boolean allowInsecureTls,
            @Value("${mail.outbound.from-override:}") String fromOverride,
            @Value("${mail.outbound.smtp.connection-timeout-ms:30000}") int connectionTimeoutMs,
            @Value("${mail.outbound.smtp.read-timeout-ms:60000}") int readTimeoutMs,
            @Value("${mail.outbound.smtp.write-timeout-ms:60000}") int writeTimeoutMs,
            @Value("${mail.outbound.smtp.debug:false}") boolean debug
    ) {
        this.enabled = enabled;
        this.localDomains = parseDomains(localDomains);
        this.host = safe(host);
        this.port = port;
        this.auth = auth;
        this.username = safe(username);
        this.password = safe(password);
        this.startTls = startTls;
        this.startTlsRequired = startTlsRequired;
        this.ssl = ssl;
        this.allowInsecureTls = allowInsecureTls;
        this.fromOverride = safe(fromOverride);
        this.connectionTimeoutMs = Math.max(3000, connectionTimeoutMs);
        this.readTimeoutMs = Math.max(5000, readTimeoutMs);
        this.writeTimeoutMs = Math.max(5000, writeTimeoutMs);
        this.debug = debug;
        this.effectiveSsl = resolveEffectiveSsl(ssl, startTls, port);
        this.effectiveStartTls = resolveEffectiveStartTls(startTls, this.effectiveSsl);

        if (enabled) {
            log.info(
                    "Outbound relay config: host={}, port={}, auth={}, ssl={}, starttls={}, starttlsRequired={}",
                    this.host,
                    this.port,
                    this.auth,
                    this.effectiveSsl,
                    this.effectiveStartTls,
                    this.startTlsRequired
            );
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public boolean isExternalRecipient(String mailbox) {
        return !isLocalMailbox(mailbox);
    }

    public void sendExternal(String envelopeSender, String recipient, String subject, String body) {
        if (!enabled) {
            return;
        }
        if (host.isBlank()) {
            throw new IllegalArgumentException("Outbound SMTP relay is enabled but host is not configured");
        }
        if (auth && (username.isBlank() || password.isBlank())) {
            throw new IllegalArgumentException("Outbound SMTP relay requires username/password");
        }

        String safeRecipient = safe(recipient).trim().toLowerCase(Locale.ROOT);
        if (safeRecipient.isBlank() || isLocalMailbox(safeRecipient)) {
            return;
        }

        try {
            Properties props = new Properties();
            props.put("mail.smtp.host", host);
            props.put("mail.smtp.port", Integer.toString(port));
            props.put("mail.smtp.auth", Boolean.toString(auth));
            props.put("mail.smtp.starttls.enable", Boolean.toString(effectiveStartTls));
            props.put("mail.smtp.starttls.required", Boolean.toString(startTlsRequired));
            props.put("mail.smtp.ssl.enable", Boolean.toString(effectiveSsl));
            props.put("mail.smtp.connectiontimeout", Integer.toString(connectionTimeoutMs));
            props.put("mail.smtp.timeout", Integer.toString(readTimeoutMs));
            props.put("mail.smtp.writetimeout", Integer.toString(writeTimeoutMs));
            props.put("mail.smtp.quitwait", "false");
            props.put("mail.smtp.ssl.protocols", "TLSv1.2 TLSv1.3");
            if (allowInsecureTls) {
                props.put("mail.smtp.ssl.trust", "*");
                props.put("mail.smtp.ssl.checkserveridentity", "false");
            } else if (!host.isBlank()) {
                props.put("mail.smtp.ssl.trust", host);
            }

            Session session;
            if (auth) {
                session = Session.getInstance(props, new Authenticator() {
                    @Override
                    protected PasswordAuthentication getPasswordAuthentication() {
                        return new PasswordAuthentication(username, password);
                    }
                });
            } else {
                session = Session.getInstance(props);
            }
            session.setDebug(debug);

            String sender = safe(envelopeSender).trim().toLowerCase(Locale.ROOT);
            String from = fromOverride.isBlank() ? sender : fromOverride;
            if (from.isBlank()) {
                throw new IllegalArgumentException("Cannot resolve From address for outbound relay");
            }

            MimeMessage msg = new MimeMessage(session);
            msg.setFrom(new InternetAddress(from));
            if (!sender.isBlank() && !from.equalsIgnoreCase(sender)) {
                msg.setReplyTo(new InternetAddress[]{new InternetAddress(sender)});
            }
            msg.setRecipients(Message.RecipientType.TO, InternetAddress.parse(safeRecipient, false));
            msg.setSubject(safe(subject), StandardCharsets.UTF_8.name());
            msg.setText(safe(body), StandardCharsets.UTF_8.name());

            Transport.send(msg);
        } catch (Exception ex) {
            throw new IllegalArgumentException(
                    "Outbound relay failed (host=" + host
                            + ", port=" + port
                            + ", ssl=" + effectiveSsl
                            + ", starttls=" + effectiveStartTls
                            + "): " + describeError(ex)
            );
        }
    }

    private boolean resolveEffectiveSsl(boolean configuredSsl, boolean configuredStartTls, int configuredPort) {
        if (configuredSsl) {
            return true;
        }
        if (!configuredStartTls && configuredPort == 465) {
            log.warn("Outbound relay: SMTP port 465 without SSL detected; forcing SSL mode");
            return true;
        }
        return false;
    }

    private boolean resolveEffectiveStartTls(boolean configuredStartTls, boolean sslMode) {
        if (sslMode) {
            return false;
        }
        return configuredStartTls;
    }

    private String describeError(Exception ex) {
        StringBuilder sb = new StringBuilder();
        Throwable cursor = ex;
        int depth = 0;
        while (cursor != null && depth < 6) {
            if (depth > 0) {
                sb.append(" <- ");
            }
            sb.append(cursor.getClass().getSimpleName());
            String message = safe(cursor.getMessage());
            if (!message.isBlank()) {
                sb.append(": ").append(message);
            }
            if (cursor instanceof MessagingException messagingException) {
                Exception next = messagingException.getNextException();
                if (next != null && next != cursor.getCause()) {
                    sb.append(" <- ").append(next.getClass().getSimpleName());
                    String nextMessage = safe(next.getMessage());
                    if (!nextMessage.isBlank()) {
                        sb.append(": ").append(nextMessage);
                    }
                }
            }
            cursor = cursor.getCause();
            depth++;
        }
        String result = sb.toString().trim();
        return result.isBlank() ? "unknown SMTP error" : result;
    }

    private boolean isLocalMailbox(String mailbox) {
        String normalized = safe(mailbox).trim().toLowerCase(Locale.ROOT);
        if (normalized.isBlank()) {
            return true;
        }
        int at = normalized.lastIndexOf('@');
        if (at < 0 || at == normalized.length() - 1) {
            return true;
        }
        String domain = normalized.substring(at + 1);
        return localDomains.contains(domain);
    }

    private Set<String> parseDomains(String raw) {
        Set<String> result = new HashSet<>();
        Arrays.stream(safe(raw).replace(";", ",").split(","))
                .map(String::trim)
                .map(v -> v.toLowerCase(Locale.ROOT))
                .filter(v -> !v.isBlank())
                .forEach(result::add);
        if (result.isEmpty()) {
            result.add("mail.local");
            result.add("localhost");
        }
        return result;
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }
}
