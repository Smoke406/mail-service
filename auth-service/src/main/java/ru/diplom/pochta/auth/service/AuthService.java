package ru.diplom.pochta.auth.service;

import java.util.Locale;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import ru.diplom.pochta.auth.dto.AuthResponse;
import ru.diplom.pochta.auth.dto.LoginRequest;
import ru.diplom.pochta.auth.dto.RegisterRequest;
import ru.diplom.pochta.auth.dto.SamlLoginRequest;
import ru.diplom.pochta.auth.entity.AuthUser;
import ru.diplom.pochta.auth.repository.AuthUserRepository;

@Service
public class AuthService {

    private final AuthUserRepository authUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final StringRedisTemplate redisTemplate;
    private final LdapAuthService ldapAuthService;
    private final OidcAuthService oidcAuthService;
    private final SamlAuthService samlAuthService;

    public AuthService(
            AuthUserRepository authUserRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            StringRedisTemplate redisTemplate,
            LdapAuthService ldapAuthService,
            OidcAuthService oidcAuthService,
            SamlAuthService samlAuthService
    ) {
        this.authUserRepository = authUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.redisTemplate = redisTemplate;
        this.ldapAuthService = ldapAuthService;
        this.oidcAuthService = oidcAuthService;
        this.samlAuthService = samlAuthService;
    }

    public void register(RegisterRequest request) {
        String username = normalizeUsername(request.username());
        String email = normalizeEmail(request.email());

        if (authUserRepository.existsByUsernameIgnoreCase(username)) {
            throw new IllegalArgumentException("Username already exists");
        }
        if (authUserRepository.existsByEmailIgnoreCase(email)) {
            throw new IllegalArgumentException("Email already exists");
        }
        AuthUser user = new AuthUser();
        user.setUsername(username);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        authUserRepository.save(user);
    }

    public AuthResponse login(LoginRequest request) {
        AuthProvider provider = AuthProvider.fromRaw(request.provider());
        return switch (provider) {
            case AUTO -> loginAuto(request);
            case LOCAL -> loginLocal(request);
            case LDAP -> loginExternal(ldapAuthService.authenticate(request.username(), request.password()), AuthProvider.LDAP);
            case OIDC -> loginExternal(oidcAuthService.authenticate(request.username(), request.password()), AuthProvider.OIDC);
            case SAML -> throw new IllegalArgumentException("Use /api/auth/login/saml for SAML authentication");
        };
    }

    public AuthResponse loginSaml(SamlLoginRequest request) {
        return loginExternal(samlAuthService.authenticate(request.samlResponse()), AuthProvider.SAML);
    }

    private AuthResponse loginAuto(LoginRequest request) {
        try {
            return loginLocal(request);
        } catch (RuntimeException ignored) {
        }
        try {
            return loginExternal(ldapAuthService.authenticate(request.username(), request.password()), AuthProvider.LDAP);
        } catch (RuntimeException ignored) {
        }
        try {
            return loginExternal(oidcAuthService.authenticate(request.username(), request.password()), AuthProvider.OIDC);
        } catch (RuntimeException ignored) {
        }
        throw new InvalidCredentialsException();
    }

    public boolean isSamlEnabled() {
        return samlAuthService.isEnabled();
    }

    private AuthResponse loginLocal(LoginRequest request) {
        String login = request.username() == null ? "" : request.username().trim();
        AuthUser user = (login.contains("@")
                ? authUserRepository.findByEmailIgnoreCase(normalizeEmail(login))
                : authUserRepository.findByUsernameIgnoreCase(normalizeUsername(login)))
                .orElseThrow(InvalidCredentialsException::new);

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }

        return issueToken(user.getUsername(), user.getEmail(), AuthProvider.LOCAL);
    }

    private AuthResponse loginExternal(ExternalIdentity identity, AuthProvider provider) {
        return issueToken(identity.username(), identity.email(), provider);
    }

    private AuthResponse issueToken(String username, String email, AuthProvider provider) {
        String token = jwtService.generateToken(username);
        redisTemplate.opsForValue().set("auth:last-login:" + username, Long.toString(System.currentTimeMillis()));
        return new AuthResponse(token, "Bearer", jwtService.getExpirationSeconds(), username, email, provider.name());
    }

    private String normalizeUsername(String username) {
        return username == null ? "" : username.trim();
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}
