package ru.diplom.pochta.auth.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Collections;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

@Service
public class OidcAuthService {

    private final RestClient restClient;
    private final String tokenUrl;
    private final String userInfoUrl;
    private final String clientId;
    private final String clientSecret;
    private final ObjectMapper objectMapper;

    public OidcAuthService(
            RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper,
            @Value("${app.oidc.token-url:http://localhost:8087/realms/pochta/protocol/openid-connect/token}") String tokenUrl,
            @Value("${app.oidc.userinfo-url:http://localhost:8087/realms/pochta/protocol/openid-connect/userinfo}") String userInfoUrl,
            @Value("${app.oidc.client-id:pochta-web}") String clientId,
            @Value("${app.oidc.client-secret:pochta-secret}") String clientSecret
    ) {
        this.restClient = restClientBuilder.build();
        this.tokenUrl = tokenUrl;
        this.userInfoUrl = userInfoUrl;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.objectMapper = objectMapper;
    }

    public ExternalIdentity authenticate(String login, String password) {
        if (login == null || login.isBlank() || password == null || password.isBlank()) {
            throw new InvalidCredentialsException();
        }

        String accessToken = fetchToken(login.trim(), password);
        Map<String, Object> userInfo = fetchUserInfo(accessToken);
        if (userInfo.isEmpty()) {
            userInfo = decodeClaims(accessToken);
        }

        String username = asString(userInfo.get("preferred_username"));
        String email = asString(userInfo.get("email"));
        if (username.isBlank()) {
            username = login.trim();
        }
        return new ExternalIdentity(username, email);
    }

    private String fetchToken(String login, String password) {
        try {
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("grant_type", "password");
            form.add("client_id", clientId);
            form.add("client_secret", clientSecret);
            form.add("username", login);
            form.add("password", password);

            Map<?, ?> tokenResponse = restClient.post()
                    .uri(tokenUrl)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(Map.class);

            if (tokenResponse == null || tokenResponse.get("access_token") == null) {
                throw new InvalidCredentialsException();
            }
            return tokenResponse.get("access_token").toString();
        } catch (Exception ex) {
            throw new InvalidCredentialsException();
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> fetchUserInfo(String accessToken) {
        try {
            Map<String, Object> profile = restClient.get()
                    .uri(userInfoUrl)
                    .header("Authorization", "Bearer " + accessToken)
                    .retrieve()
                    .body(Map.class);
            return profile == null ? Collections.emptyMap() : profile;
        } catch (Exception ex) {
            return Collections.emptyMap();
        }
    }

    private String asString(Object value) {
        return value == null ? "" : value.toString();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> decodeClaims(String accessToken) {
        try {
            String[] parts = accessToken.split("\\.");
            if (parts.length < 2) {
                return Collections.emptyMap();
            }
            byte[] payloadBytes = Base64.getUrlDecoder().decode(parts[1]);
            String payload = new String(payloadBytes, StandardCharsets.UTF_8);
            Map<String, Object> claims = objectMapper.readValue(payload, Map.class);
            return claims == null ? Collections.emptyMap() : claims;
        } catch (Exception ex) {
            return Collections.emptyMap();
        }
    }
}
