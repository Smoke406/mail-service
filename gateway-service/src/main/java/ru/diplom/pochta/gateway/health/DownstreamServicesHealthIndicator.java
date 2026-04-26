package ru.diplom.pochta.gateway.health;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

@Component("downstreamServices")
public class DownstreamServicesHealthIndicator implements HealthIndicator {

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(2))
            .build();

    private final Map<String, String> services;

    public DownstreamServicesHealthIndicator(
            @Value("${AUTH_SERVICE_URL:http://localhost:8081}") String authServiceUrl,
            @Value("${USER_SERVICE_URL:http://localhost:8082}") String userServiceUrl,
            @Value("${MAIL_SERVICE_URL:http://localhost:8083}") String mailServiceUrl,
            @Value("${ATTACHMENT_SERVICE_URL:http://localhost:8084}") String attachmentServiceUrl,
            @Value("${NOTIFICATION_SERVICE_URL:http://localhost:8085}") String notificationServiceUrl,
            @Value("${AUDIT_SERVICE_URL:http://localhost:8086}") String auditServiceUrl
    ) {
        this.services = Map.of(
                "auth-service", authServiceUrl,
                "user-service", userServiceUrl,
                "mail-service", mailServiceUrl,
                "attachment-service", attachmentServiceUrl,
                "notification-service", notificationServiceUrl,
                "audit-service", auditServiceUrl
        );
    }

    @Override
    public Health health() {
        boolean allUp = true;
        Map<String, Object> details = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : services.entrySet()) {
            ProbeResult result = probe(entry.getValue());
            allUp &= result.up();
            details.put(entry.getKey(), Map.of(
                    "url", entry.getValue(),
                    "status", result.status(),
                    "httpCode", result.httpCode()
            ));
        }
        return allUp ? Health.up().withDetails(details).build() : Health.down().withDetails(details).build();
    }

    ProbeResult probe(String baseUrl) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(trimTrailingSlash(baseUrl) + "/actuator/health"))
                .timeout(Duration.ofSeconds(3))
                .GET()
                .build();
        try {
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            boolean up = response.statusCode() >= 200 && response.statusCode() < 300;
            return new ProbeResult(up, up ? "UP" : "DOWN", response.statusCode());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return new ProbeResult(false, shortMessage(ex), -1);
        } catch (IOException ex) {
            return new ProbeResult(false, shortMessage(ex), -1);
        }
    }

    private String trimTrailingSlash(String value) {
        return value != null && value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    private String shortMessage(Exception ex) {
        String message = ex.getMessage();
        if (message == null || message.isBlank()) {
            return ex.getClass().getSimpleName();
        }
        return ex.getClass().getSimpleName() + ": " + message;
    }

    record ProbeResult(boolean up, String status, int httpCode) {
    }
}
