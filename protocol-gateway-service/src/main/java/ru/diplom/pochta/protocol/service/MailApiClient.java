package ru.diplom.pochta.protocol.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import ru.diplom.pochta.protocol.config.ProtocolGatewayProperties;

@Service
public class MailApiClient {
    public enum MailFolder {
        INBOX,
        SENT,
        DRAFTS
    }

    private final ProtocolGatewayProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public MailApiClient(ProtocolGatewayProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    public AuthSession authenticateLocal(String username, String password) {
        try {
            String requestBody = objectMapper.writeValueAsString(Map.of(
                    "username", username,
                    "password", password,
                    "provider", "LOCAL"
            ));
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl() + "/api/auth/login"))
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(10))
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                throw new IllegalArgumentException("Invalid credentials");
            }

            JsonNode json = objectMapper.readTree(response.body());
            String token = json.path("accessToken").asText("");
            String email = json.path("email").asText("");
            String resolvedUsername = json.path("username").asText(username);
            if (token.isBlank()) {
                throw new IllegalArgumentException("Auth token is empty");
            }
            String mailbox = email.isBlank() ? resolvedUsername : email;
            return new AuthSession(token, mailbox.toLowerCase(Locale.ROOT), resolvedUsername);
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Auth service request failed", ex);
        }
    }

    public List<MailItem> inbox(AuthSession authSession) {
        return messages(authSession, MailFolder.INBOX);
    }

    public List<MailItem> outbox(AuthSession authSession) {
        return messages(authSession, MailFolder.SENT);
    }

    public List<MailItem> drafts(AuthSession authSession) {
        return messages(authSession, MailFolder.DRAFTS);
    }

    public List<MailItem> messages(AuthSession authSession, MailFolder folder) {
        try {
            String mailbox = authSession.mailbox();
            String encodedMailbox = encode(mailbox);
            String path = switch (folder) {
                case INBOX -> "/api/mails/inbox/";
                case SENT -> "/api/mails/outbox/";
                case DRAFTS -> "/api/mails/drafts/";
            };
            String uri = baseUrl() + path + encodedMailbox + "?actor=" + encodedMailbox;
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(uri))
                    .header("Authorization", "Bearer " + authSession.token())
                    .timeout(Duration.ofSeconds(10))
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                throw new IllegalStateException("Mail list request failed with HTTP " + response.statusCode());
            }

            JsonNode array = objectMapper.readTree(response.body());
            List<MailItem> result = new ArrayList<>();
            if (!array.isArray()) {
                return result;
            }

            for (JsonNode node : array) {
                boolean seen = !node.path("readAt").asText("").isBlank();
                result.add(new MailItem(
                        node.path("id").asLong(),
                        node.path("sender").asText(""),
                        node.path("recipient").asText(""),
                        node.path("subject").asText(""),
                        node.path("body").asText(""),
                        parseDate(node.path("createdAt").asText("")),
                        seen
                ));
            }
            return result;
        } catch (Exception ex) {
            throw new IllegalStateException("Mail list request failed", ex);
        }
    }

    public void markRead(AuthSession authSession, long mailId) {
        try {
            String mailbox = encode(authSession.mailbox());
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl() + "/api/mails/" + mailId + "/read?recipient=" + mailbox + "&actor=" + mailbox))
                    .header("Authorization", "Bearer " + authSession.token())
                    .timeout(Duration.ofSeconds(10))
                    .POST(HttpRequest.BodyPublishers.noBody())
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                throw new IllegalStateException("Mark read request failed with HTTP " + response.statusCode());
            }
        } catch (Exception ex) {
            throw new IllegalStateException("Mark read request failed", ex);
        }
    }

    public void sendViaLmtp(AuthSession authSession, List<String> recipients, String subject, String body) {
        send(authSession, recipients, subject, body, false);
    }

    public void saveDraft(AuthSession authSession, String recipient, String subject, String body) {
        String target = recipient == null || recipient.isBlank() ? authSession.mailbox() : recipient;
        send(authSession, List.of(target), subject, body, true);
    }

    public boolean appendImported(
            AuthSession authSession,
            MailFolder folder,
            String sender,
            String recipient,
            String subject,
            String body,
            boolean seen
    ) {
        try {
            String mailbox = authSession.mailbox();
            String normalizedSender = normalizeAddress(sender, mailbox);
            String normalizedRecipient = normalizeAddress(recipient, mailbox);
            String effectiveSubject = subject == null || subject.isBlank() ? "(no subject)" : subject;
            String effectiveBody = body == null || body.isBlank() ? "(empty)" : body;

            String status;
            String targetRecipient = normalizedRecipient;
            switch (folder) {
                case DRAFTS -> {
                    status = "DRAFT";
                    targetRecipient = mailbox;
                }
                case SENT -> {
                    status = "SENT";
                    if (targetRecipient.isBlank()) {
                        targetRecipient = mailbox;
                    }
                }
                case INBOX -> {
                    status = seen ? "READ" : "IMPORTED";
                    targetRecipient = mailbox;
                }
                default -> {
                    status = "IMPORTED";
                    targetRecipient = mailbox;
                }
            }

            Map<String, Object> message = new LinkedHashMap<>();
            message.put("sender", normalizedSender.isBlank() ? mailbox : normalizedSender);
            message.put("recipient", targetRecipient);
            message.put("subject", effectiveSubject);
            message.put("body", effectiveBody);
            message.put("status", status);
            message.put("priority", "NORMAL");
            message.put("deliveryReceiptRequested", false);
            message.put("readReceiptRequested", false);
            message.put("replyRequired", false);
            message.put("pgpSigned", false);
            message.put("pgpEncrypted", false);

            Map<String, Object> requestPayload = new LinkedHashMap<>();
            requestPayload.put("actor", mailbox);
            requestPayload.put("mailbox", mailbox);
            requestPayload.put("messages", List.of(message));

            String requestBody = objectMapper.writeValueAsString(requestPayload);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl() + "/api/mails/import"))
                    .header("Authorization", "Bearer " + authSession.token())
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(15))
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return response.statusCode() == 200;
        } catch (Exception ex) {
            return false;
        }
    }

    private void send(AuthSession authSession, List<String> recipients, String subject, String body, boolean saveAsDraft) {
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("actor", authSession.mailbox());
            payload.put("sender", authSession.mailbox());
            payload.put("recipient", String.join(", ", recipients));
            payload.put("subject", subject == null || subject.isBlank() ? "(no subject)" : subject);
            payload.put("body", body == null || body.isBlank() ? "(empty)" : body);
            payload.put("attachmentIds", List.of());
            payload.put("priority", "NORMAL");
            payload.put("deliveryReceiptRequested", true);
            payload.put("readReceiptRequested", false);
            payload.put("replyRequired", false);
            payload.put("pgpSignRequested", false);
            payload.put("pgpEncryptRequested", false);
            payload.put("saveAsDraft", saveAsDraft);

            String requestBody = objectMapper.writeValueAsString(payload);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl() + "/api/mails"))
                    .header("Authorization", "Bearer " + authSession.token())
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(10))
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                throw new IllegalStateException("Mail send request failed with HTTP " + response.statusCode() + ": " + response.body());
            }
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Mail send request failed: " + ex.getMessage(), ex);
        }
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private OffsetDateTime parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return OffsetDateTime.parse(value);
        } catch (Exception ex) {
            return null;
        }
    }

    private String normalizeAddress(String value, String mailbox) {
        if (value == null || value.isBlank()) {
            return "";
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (normalized.contains("@")) {
            return normalized;
        }
        int at = mailbox.indexOf('@');
        if (at > 0 && at < mailbox.length() - 1) {
            return normalized + mailbox.substring(at);
        }
        return normalized;
    }

    private String baseUrl() {
        String value = properties.apiBaseUrl();
        if (value == null || value.isBlank()) {
            return "http://gateway-service:8080";
        }
        return value;
    }

    public record AuthSession(String token, String mailbox, String username) {
    }

    public record MailItem(
            long id,
            String sender,
            String recipient,
            String subject,
            String body,
            OffsetDateTime createdAt,
            boolean seen
    ) {
    }
}
