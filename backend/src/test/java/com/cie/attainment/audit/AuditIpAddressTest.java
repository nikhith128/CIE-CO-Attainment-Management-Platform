package com.cie.attainment.audit;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AuditIpAddressTest {

    @Test
    void acceptsIpv4AndIpv6Literals() {
        assertThat(AuditIpAddress.normalize("192.168.1.10")).isEqualTo("192.168.1.10");
        assertThat(AuditIpAddress.normalize(" 10.0.0.1 ")).isEqualTo("10.0.0.1");
        assertThat(AuditIpAddress.normalize("::1")).isEqualTo("0:0:0:0:0:0:0:1");
    }

    @Test
    void rejectsHostNamesWithoutResolvingThem() {
        assertThat(AuditIpAddress.normalize("localhost")).isNull();
        assertThat(AuditIpAddress.normalize("example.com")).isNull();
    }

    @Test
    void rejectsMalformedLiterals() {
        assertThat(AuditIpAddress.normalize("999.1.1.1")).isNull();
        assertThat(AuditIpAddress.normalize("256.1.1.1")).isNull();
        // InetAddress.getByName would accept these as legacy classful shorthand (1.2.0.3, 0.0.0.1).
        assertThat(AuditIpAddress.normalize("1.2.3")).isNull();
        assertThat(AuditIpAddress.normalize("1")).isNull();
        assertThat(AuditIpAddress.normalize("01.2.3.4")).isNull();
        assertThat(AuditIpAddress.normalize("not an ip")).isNull();
    }

    @Test
    void rejectsNullAndBlank() {
        assertThat(AuditIpAddress.normalize(null)).isNull();
        assertThat(AuditIpAddress.normalize("   ")).isNull();
    }
}
