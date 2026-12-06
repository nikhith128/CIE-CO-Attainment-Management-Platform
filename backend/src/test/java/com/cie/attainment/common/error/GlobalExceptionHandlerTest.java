package com.cie.attainment.common.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cie.attainment.common.correlation.CorrelationId;
import com.cie.attainment.common.correlation.CorrelationIdFilter;
import com.fasterxml.jackson.databind.DeserializationFeature;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Verifies the documented error envelope for domain, validation, framework and unexpected
 * failures, without starting a Spring context or a security filter chain.
 */
class GlobalExceptionHandlerTest {

    private static final String CORRELATION_ID = "test-correlation-0001";

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        // Mirrors application.yml: unknown request properties must be rejected.
        var objectMapper = Jackson2ObjectMapperBuilder.json()
                .featuresToEnable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build();

        mockMvc = MockMvcBuilders.standaloneSetup(new ProbeController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .setMessageConverters(new MappingJackson2HttpMessageConverter(objectMapper))
                .addFilters(new CorrelationIdFilter())
                .build();
    }

    @Test
    void notFoundUsesTheErrorEnvelope() throws Exception {
        mockMvc.perform(get("/probe/not-found")
                        .header(CorrelationId.HEADER, CORRELATION_ID))
                .andExpect(status().isNotFound())
                .andExpect(header().string(CorrelationId.HEADER, CORRELATION_ID))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Department not found: 42"))
                .andExpect(jsonPath("$.path").value("/probe/not-found"))
                .andExpect(jsonPath("$.correlationId").value(CORRELATION_ID))
                .andExpect(jsonPath("$.timestamp",
                        matchesPattern("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z$")))
                .andExpect(jsonPath("$.details").isArray());
    }

    @Test
    void conflictUsesTheErrorEnvelope() throws Exception {
        mockMvc.perform(get("/probe/conflict"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.message").value("Course code already exists."));
    }

    @Test
    void forbiddenUsesTheErrorEnvelope() throws Exception {
        mockMvc.perform(get("/probe/forbidden"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH_FORBIDDEN"));
    }

    @Test
    void methodSecurityAccessDeniedUsesTheErrorEnvelope() throws Exception {
        mockMvc.perform(get("/probe/access-denied"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH_FORBIDDEN"))
                .andExpect(jsonPath("$.message")
                        .value("You do not have permission to perform this action."));
    }

    @Test
    void rateLimitExceptionSetsRetryAfterHeader() throws Exception {
        mockMvc.perform(get("/probe/rate-limited"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "900"))
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
    }

    @Test
    void beanValidationReturnsFieldLevelDetails() throws Exception {
        mockMvc.perform(post("/probe/body")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").value("name"))
                .andExpect(jsonPath("$.details[0].code").value("REQUIRED_FIELD_MISSING"));
    }

    @Test
    void unknownPropertyIsRejectedWithAStableCode() throws Exception {
        mockMvc.perform(post("/probe/body")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"ok\",\"unexpected\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("UNKNOWN_PROPERTY"))
                .andExpect(jsonPath("$.details[0].field").value("unexpected"));
    }

    @Test
    void malformedJsonIsRejected() throws Exception {
        mockMvc.perform(post("/probe/body")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_FORMAT"));
    }

    @Test
    void unexpectedFailureIsGenericAndDoesNotLeakInternals() throws Exception {
        MvcResult result = mockMvc.perform(get("/probe/unexpected"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.details").isArray())
                .andExpect(jsonPath("$.path").value("/probe/unexpected"))
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertThat(body)
                .doesNotContain("boom")
                .doesNotContain("IllegalStateException")
                .doesNotContain("at com.cie");
    }

    @Test
    void generatesAndEchoesACorrelationIdWhenTheClientSendsNone() throws Exception {
        MvcResult result = mockMvc.perform(get("/probe/conflict"))
                .andExpect(header().exists(CorrelationId.HEADER))
                .andReturn();

        String header = result.getResponse().getHeader(CorrelationId.HEADER);
        assertThat(header).isNotBlank();
        assertThat(header).matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
        assertThat(result.getResponse().getContentAsString()).contains(header);
    }

    @RestController
    @RequestMapping("/probe")
    static class ProbeController {

        @GetMapping("/not-found")
        void notFound() {
            throw new NotFoundException("Department", 42);
        }

        @GetMapping("/conflict")
        void conflict() {
            throw new ConflictException("Course code already exists.");
        }

        @GetMapping("/forbidden")
        void forbidden() {
            throw new ForbiddenException("Not assigned to this course.");
        }

        @GetMapping("/access-denied")
        void accessDenied() {
            throw new AccessDeniedException("denied by method security");
        }

        @GetMapping("/rate-limited")
        void rateLimited() {
            throw new RateLimitException("Too many attempts.", 900);
        }

        @GetMapping("/unexpected")
        void unexpected() {
            throw new IllegalStateException("boom: internal detail that must not leak");
        }

        @PostMapping("/body")
        void body(@Valid @RequestBody ProbeBody body) {
            // Body content is irrelevant; validation runs before this method.
        }

        record ProbeBody(@NotBlank(message = "must not be blank") String name) {
        }
    }
}
