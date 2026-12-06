package com.cie.attainment;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@ActiveProfiles("test")
class CieAttainmentApplicationTests {

    // The test profile has no DataSource; audit and idempotency beans only need the type.
    @MockitoBean
    private NamedParameterJdbcTemplate jdbcTemplate;

    @Test
    void contextLoads() {
        // Verifies that the skeleton, security policy and OpenAPI configuration wire together
        // without a database. Database wiring is covered by the integration profile.
    }
}
