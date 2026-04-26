package ru.diplom.pochta.auth.controller;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;
import java.util.Map;
import ru.diplom.pochta.auth.dto.AuthResponse;
import ru.diplom.pochta.auth.dto.LoginRequest;
import ru.diplom.pochta.auth.dto.RegisterRequest;
import ru.diplom.pochta.auth.dto.SamlLoginRequest;
import ru.diplom.pochta.auth.dto.ValidateResponse;
import ru.diplom.pochta.auth.service.AuthService;
import ru.diplom.pochta.auth.service.JwtService;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final JwtService jwtService;

    public AuthController(AuthService authService, JwtService jwtService) {
        this.authService = authService;
        this.jwtService = jwtService;
    }

    @PostMapping("/register")
    public ResponseEntity<Void> register(@RequestBody @Valid RegisterRequest request) {
        authService.register(request);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@RequestBody @Valid LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/login/saml")
    public ResponseEntity<AuthResponse> loginSaml(@RequestBody @Valid SamlLoginRequest request) {
        return ResponseEntity.ok(authService.loginSaml(request));
    }

    @GetMapping("/providers")
    public ResponseEntity<Map<String, Object>> providers() {
        boolean samlSupported = authService.isSamlEnabled();
        return ResponseEntity.ok(Map.of(
                "defaultProvider", "AUTO",
                "supportedProviders", samlSupported
                        ? List.of("AUTO", "LOCAL", "LDAP", "OIDC", "SAML")
                        : List.of("AUTO", "LOCAL", "LDAP", "OIDC"),
                "samlSupported", samlSupported
        ));
    }

    @GetMapping("/validate")
    public ResponseEntity<ValidateResponse> validate(@RequestHeader("Authorization") String authHeader) {
        String token = extractToken(authHeader);
        String username = jwtService.validateAndExtractUsername(token);
        return ResponseEntity.ok(new ValidateResponse(username, true));
    }

    private String extractToken(String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            throw new IllegalArgumentException("Missing bearer token");
        }
        return authHeader.substring(7);
    }
}
