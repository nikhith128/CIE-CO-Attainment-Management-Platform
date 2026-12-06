package com.cie.attainment.common.idempotency;

import com.cie.attainment.common.error.ApiErrorDetail;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.security.AuthenticatedActor;
import com.cie.attainment.common.web.ApiErrorWriter;
import com.cie.attainment.common.web.CachedBodyRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

/**
 * Durable replay protection for {@code Idempotency-Key}.
 *
 * <p>Runs after the security chain (order {@code -90} against security's {@code -100}) so the actor
 * is known. Only JSON mutations are handled: multipart uploads are hashed by file checksum in the
 * import module instead of being buffered in memory here.</p>
 *
 * <p>When a key is supplied, mutated and JSON:
 * <ol>
 *   <li>the body is buffered once and fingerprinted;</li>
 *   <li>the service decides execute / replay / conflict;</li>
 *   <li>a successful or client-error result is stored and replayed for the same key.</li>
 * </ol>
 * Keys are optional unless the path matches {@code app.idempotency.required-paths}.</p>
 */
@Component
@Order(IdempotencyFilter.ORDER)
public class IdempotencyFilter extends OncePerRequestFilter {

    /** Ordered after Spring Security's filter chain ({@code -100}) and before MVC. */
    public static final int ORDER = -90;

    public static final String HEADER = "Idempotency-Key";
    public static final String REPLAYED_HEADER = "Idempotent-Replayed";

    private static final Logger log = LoggerFactory.getLogger(IdempotencyFilter.class);

    private static final Pattern UUID_FORMAT = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    private static final Set<String> MUTATING_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");

    private static final int MAX_STORED_RESPONSE_BYTES = 1024 * 1024;

    private final IdempotencyService idempotencyService;
    private final IdempotencyProperties properties;
    private final ApiErrorWriter errorWriter;
    private final ObjectMapper objectMapper;
    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    public IdempotencyFilter(
            IdempotencyService idempotencyService,
            IdempotencyProperties properties,
            ApiErrorWriter errorWriter,
            ObjectMapper objectMapper) {
        this.idempotencyService = idempotencyService;
        this.properties = properties;
        this.errorWriter = errorWriter;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        if (!MUTATING_METHODS.contains(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String key = request.getHeader(HEADER);

        if (key == null || key.isBlank()) {
            if (requiresKey(request)) {
                errorWriter.write(
                        response,
                        request,
                        ErrorCode.IDEMPOTENCY_KEY_REQUIRED,
                        "The Idempotency-Key header is required for this endpoint.",
                        List.of(new ApiErrorDetail(
                                HEADER,
                                ErrorCode.IDEMPOTENCY_KEY_REQUIRED.name(),
                                "Send a UUID in the Idempotency-Key header.",
                                null)));
                return;
            }
            filterChain.doFilter(request, response);
            return;
        }

        if (!UUID_FORMAT.matcher(key).matches()) {
            errorWriter.write(
                    response,
                    request,
                    ErrorCode.INVALID_FORMAT,
                    "The Idempotency-Key header is not a valid UUID.",
                    List.of(new ApiErrorDetail(
                            HEADER,
                            ErrorCode.INVALID_FORMAT.name(),
                            "Idempotency-Key must be a UUID.",
                            null)));
            return;
        }

        AuthenticatedActor actor = currentActor();
        if (actor == null || isMultipart(request)) {
            // Anonymous endpoints (login) are not idempotent; multipart is the importing module's job.
            filterChain.doFilter(request, response);
            return;
        }

        CachedBodyRequest cachedRequest = new CachedBodyRequest(request);
        IdempotencyScope scope = new IdempotencyScope(
                actor.institutionId(),
                actor.userId(),
                request.getMethod(),
                request.getRequestURI(),
                key);
        String fingerprint = RequestFingerprint.of(cachedRequest, cachedRequest.body());

        IdempotencyDecision decision = idempotencyService.begin(scope, fingerprint);
        if (decision instanceof IdempotencyDecision.Replay replay) {
            replay(response, replay);
            return;
        }
        if (decision instanceof IdempotencyDecision.Conflict conflict) {
            errorWriter.write(
                    response, request, conflict.code(), conflict.message(), List.of());
            return;
        }

        execute(scope, cachedRequest, response, filterChain);
    }

    private void execute(
            IdempotencyScope scope,
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws IOException, ServletException {

        ContentCachingResponseWrapper cachedResponse = new ContentCachingResponseWrapper(response);
        cachedResponse.setHeader(REPLAYED_HEADER, "false");
        try {
            filterChain.doFilter(request, cachedResponse);
            idempotencyService.complete(
                    scope,
                    cachedResponse.getStatus(),
                    storableBody(cachedResponse));
        } catch (IOException | ServletException | RuntimeException exception) {
            idempotencyService.fail(scope);
            throw exception;
        } finally {
            cachedResponse.copyBodyToResponse();
        }
    }

    private String storableBody(ContentCachingResponseWrapper response) {
        if (response.getStatus() >= 500) {
            return null;
        }
        byte[] content = response.getContentAsByteArray();
        if (content.length == 0 || content.length > MAX_STORED_RESPONSE_BYTES) {
            return null;
        }
        String contentType = response.getContentType();
        if (contentType == null
                || !contentType.toLowerCase().startsWith(MediaType.APPLICATION_JSON_VALUE)) {
            return null;
        }
        String body = new String(content, StandardCharsets.UTF_8);
        try {
            objectMapper.readTree(body);
            return body;
        } catch (IOException exception) {
            log.warn("Not storing a non-JSON idempotent response body for {}", response.getStatus());
            return null;
        }
    }

    private static void replay(HttpServletResponse response, IdempotencyDecision.Replay replay)
            throws IOException {
        response.setStatus(replay.status());
        response.setHeader(REPLAYED_HEADER, "true");
        if (replay.body() != null) {
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getWriter().write(replay.body());
        }
    }

    private boolean requiresKey(HttpServletRequest request) {
        if (properties.requiredPaths().isEmpty()) {
            return false;
        }
        String path = request.getRequestURI();
        return properties.requiredPaths().stream()
                .anyMatch(pattern -> pathMatcher.match(pattern, path));
    }

    private static boolean isMultipart(HttpServletRequest request) {
        String contentType = request.getContentType();
        return contentType != null && contentType.toLowerCase().startsWith("multipart/");
    }

    private static AuthenticatedActor currentActor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null
                && authentication.getPrincipal() instanceof AuthenticatedActor actor) {
            return actor;
        }
        return null;
    }
}
