package io.github.yatoenough.payment_service.idempotency;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Produces a stable SHA-256 fingerprint of an operation and its request fields. */
@Component
public class RequestHasher {

    public String hash(String operation, Object... fields) {
        StringBuilder canonical = new StringBuilder();
        append(canonical, operation);
        for (Object field : fields) {
            append(canonical, String.valueOf(field));
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    // length-prefixing keeps field boundaries unambiguous
    private static void append(StringBuilder sb, String value) {
        sb.append(value.length()).append(':').append(value).append(';');
    }
}
