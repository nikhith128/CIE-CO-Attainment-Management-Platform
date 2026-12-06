package com.cie.attainment.common.idempotency;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Fingerprints a request so a reused key with different content can be detected.
 *
 * <p>The fingerprint covers method, path, raw query string and body. It is not a security boundary;
 * it exists to distinguish "retry of the same request" from "same key, different payload".</p>
 */
public final class RequestFingerprint {

    private static final String ALGORITHM = "SHA-256";

    private RequestFingerprint() {
    }

    public static String of(HttpServletRequest request, byte[] body) {
        try {
            MessageDigest digest = MessageDigest.getInstance(ALGORITHM);
            update(digest, request.getMethod());
            update(digest, request.getRequestURI());
            update(digest, request.getQueryString() == null ? "" : request.getQueryString());
            digest.update(body == null ? new byte[0] : body);
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(ALGORITHM + " is not available", exception);
        }
    }

    private static void update(MessageDigest digest, String value) {
        digest.update(value.getBytes(StandardCharsets.UTF_8));
        digest.update((byte) '\n');
    }
}
