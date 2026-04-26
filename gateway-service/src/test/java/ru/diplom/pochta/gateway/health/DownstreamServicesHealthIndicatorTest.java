package ru.diplom.pochta.gateway.health;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.health.Status;

class DownstreamServicesHealthIndicatorTest {

    @Test
    void healthIsDownWhenAnyDependencyFails() {
        DownstreamServicesHealthIndicator indicator = new DownstreamServicesHealthIndicator(
                "http://auth",
                "http://user",
                "http://mail",
                "http://attachment",
                "http://notification",
                "http://audit"
        ) {
            @Override
            ProbeResult probe(String baseUrl) {
                return baseUrl.contains("mail")
                        ? new ProbeResult(false, "DOWN", 503)
                        : new ProbeResult(true, "UP", 200);
            }
        };

        assertEquals(Status.DOWN, indicator.health().getStatus());
    }
}
