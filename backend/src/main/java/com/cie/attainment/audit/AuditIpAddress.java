package com.cie.attainment.audit;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.regex.Pattern;

/**
 * Converts a request's remote address into a value PostgreSQL accepts for {@code inet}.
 *
 * <p>Only IP literals are accepted. Host names are rejected without a DNS lookup, and legacy
 * classful shorthand such as {@code 1.2.3} is rejected too: {@code InetAddress.getByName("1.2.3")}
 * would silently accept it as {@code 1.2.0.3}. {@code X-Forwarded-For} is deliberately ignored until
 * the deployment defines a trusted proxy list.</p>
 */
public final class AuditIpAddress {

    /** Four decimal octets, 0-255, no leading zeros. */
    private static final Pattern IPV4 = Pattern.compile(
            "^(25[0-5]|2[0-4][0-9]|1[0-9][0-9]|[1-9]?[0-9])"
                    + "(\\.(25[0-5]|2[0-4][0-9]|1[0-9][0-9]|[1-9]?[0-9])){3}$");

    /** Characters that can appear in an IPv6 literal, including an embedded IPv4 tail. */
    private static final Pattern IPV6_CHARS = Pattern.compile("^[0-9A-Fa-f:.]+$");

    private AuditIpAddress() {
    }

    /** Returns the canonical literal, or {@code null} when the input is not an IP address. */
    public static String normalize(String candidate) {
        if (candidate == null) {
            return null;
        }
        String value = candidate.trim();
        if (value.isEmpty()) {
            return null;
        }
        if (IPV4.matcher(value).matches()) {
            return value;
        }
        if (value.indexOf(':') < 0 || !IPV6_CHARS.matcher(value).matches()) {
            return null;
        }
        try {
            return InetAddress.getByName(value).getHostAddress();
        } catch (UnknownHostException | SecurityException exception) {
            return null;
        }
    }
}
