package com.cie.attainment;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class CieAttainmentApplicationTests {

    @Test
    void contextLoads() {
        // Verifies that the skeleton, security policy and OpenAPI configuration wire together
        // without a database. Database wiring is covered by the integration profile.
    }
}
