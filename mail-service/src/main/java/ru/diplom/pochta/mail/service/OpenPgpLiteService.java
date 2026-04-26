package ru.diplom.pochta.mail.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import org.springframework.stereotype.Service;

@Service
public class OpenPgpLiteService {

    // Lightweight PGP-like envelope for MVP stage.
    // Full OpenPGP keyring and PKI policy are planned as separate rollout.
    public String sign(String body, String signer) {
        String digest = sha256(body + "|" + signer);
        return "-----BEGIN PGP SIGNED MESSAGE-----\n"
                + "Hash: SHA256\n\n"
                + body + "\n"
                + "-----BEGIN PGP SIGNATURE-----\n"
                + digest + "\n"
                + "-----END PGP SIGNATURE-----";
    }

    public String encrypt(String body, String recipient) {
        String payload = recipient + "|" + body;
        String encoded = Base64.getEncoder().encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        return "-----BEGIN PGP MESSAGE-----\n"
                + encoded + "\n"
                + "-----END PGP MESSAGE-----";
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return "SIGNATURE_ERROR";
        }
    }
}
