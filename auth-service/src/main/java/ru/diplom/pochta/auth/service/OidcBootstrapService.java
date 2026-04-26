package ru.diplom.pochta.auth.service;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

@Component
public class OidcBootstrapService implements InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(OidcBootstrapService.class);

    private final RestClient restClient;
    private final boolean enabled;
    private final String adminTokenUrl;
    private final String adminUsersBaseUrl;
    private final String adminUsername;
    private final String adminPassword;
    private final String usernamesRaw;

    public OidcBootstrapService(
            RestClient.Builder restClientBuilder,
            @Value("${app.oidc.bootstrap.enabled:false}") boolean enabled,
            @Value("${app.oidc.bootstrap.admin-token-url:http://keycloak:8080/realms/master/protocol/openid-connect/token}") String adminTokenUrl,
            @Value("${app.oidc.bootstrap.admin-users-base-url:http://keycloak:8080/admin/realms/pochta/users}") String adminUsersBaseUrl,
            @Value("${app.oidc.bootstrap.admin-username:admin}") String adminUsername,
            @Value("${app.oidc.bootstrap.admin-password:admin}") String adminPassword,
            @Value("${app.oidc.bootstrap.usernames:oidcdemo1,oidcdemo2}") String usernamesRaw
    ) {
        this.restClient = restClientBuilder.build();
        this.enabled = enabled;
        this.adminTokenUrl = adminTokenUrl;
        this.adminUsersBaseUrl = adminUsersBaseUrl;
        this.adminUsername = adminUsername;
        this.adminPassword = adminPassword;
        this.usernamesRaw = usernamesRaw;
    }

    @Override
    public void afterPropertiesSet() {
        if (!enabled) {
            return;
        }
        try {
            String token = fetchAdminToken();
            List<String> usernames = Arrays.stream(usernamesRaw.split(","))
                    .map(String::trim)
                    .filter(v -> !v.isBlank())
                    .toList();
            for (String username : usernames) {
                ensureUserReady(token, username);
            }
            log.info("OIDC bootstrap completed for {} users", usernames.size());
        } catch (Exception ex) {
            log.warn("OIDC bootstrap failed: {}", ex.getMessage());
        }
    }

    private String fetchAdminToken() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "password");
        form.add("client_id", "admin-cli");
        form.add("username", adminUsername);
        form.add("password", adminPassword);

        Map<?, ?> tokenResponse = restClient.post()
                .uri(adminTokenUrl)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(Map.class);
        if (tokenResponse == null || tokenResponse.get("access_token") == null) {
            throw new IllegalStateException("admin token is empty");
        }
        return tokenResponse.get("access_token").toString();
    }

    @SuppressWarnings("unchecked")
    private void ensureUserReady(String adminToken, String username) {
        List<Map<String, Object>> users = restClient.get()
                .uri(adminUsersBaseUrl + "?username={username}", username)
                .header("Authorization", "Bearer " + adminToken)
                .retrieve()
                .body(List.class);

        if (users == null || users.isEmpty()) {
            log.warn("OIDC bootstrap: user '{}' not found", username);
            return;
        }

        Map<String, Object> user = users.get(0);
        Object id = user.get("id");
        if (id == null) {
            log.warn("OIDC bootstrap: user '{}' has no id", username);
            return;
        }

        user.put("enabled", true);
        user.put("emailVerified", true);
        user.put("requiredActions", List.of());
        user.put("firstName", safeString(user.get("firstName"), "OIDC"));
        user.put("lastName", safeString(user.get("lastName"), username));

        restClient.put()
                .uri(adminUsersBaseUrl + "/{id}", id.toString())
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(user)
                .retrieve()
                .toBodilessEntity();
    }

    private String safeString(Object value, String fallback) {
        String text = value == null ? "" : value.toString().trim();
        return text.isEmpty() ? fallback : text;
    }
}
