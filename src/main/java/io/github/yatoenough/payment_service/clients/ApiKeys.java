package io.github.yatoenough.payment_service.clients;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Generates and hashes API keys. Keys are 256 bits of randomness, so a fast hash is enough
 * (unlike passwords, they cannot be brute-forced from a dictionary).
 */
@Component
public class ApiKeys {

    private static final String PREFIX = "sk_";
    private static final int KEY_BYTES = 32;
    private static final int DISPLAY_PREFIX_LENGTH = 8;

    private final SecureRandom random = new SecureRandom();

    public String generate() {
        byte[] bytes = new byte[KEY_BYTES];
        random.nextBytes(bytes);
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String hash(String rawKey) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawKey.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    /** First characters of a key, safe to store and log for identification. */
    public static String displayPrefix(String rawKey) {
        return rawKey.substring(0, Math.min(DISPLAY_PREFIX_LENGTH, rawKey.length()));
    }
}
