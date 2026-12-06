package com.cie.attainment.common.web;

import com.cie.attainment.common.error.ValidationException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Builds a validated, stable {@link Pageable} from explicit request parameters.
 *
 * <p>Rules from {@code docs/10-API-DOCUMENTATION.md} §4.1:</p>
 * <ul>
 *   <li>{@code page} is zero-based and defaults to {@value #DEFAULT_PAGE}.</li>
 *   <li>{@code size} defaults to {@value #DEFAULT_SIZE} and must be between 1 and
 *       {@value #MAX_SIZE}; out-of-range values are rejected with {@code 400}, not silently
 *       clamped (see ADR-002).</li>
 *   <li>{@code sort} accepts {@code field,asc|desc} only for fields on the endpoint's allow-list.</li>
 *   <li>An {@code id,asc} tiebreaker is appended so paging cannot shift between requests.</li>
 * </ul>
 *
 * <p>Controllers must never pass a raw {@code Sort} or {@code Pageable} straight from the request,
 * because Spring Data would accept any property name.</p>
 */
public final class PageRequestFactory {

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 25;
    public static final int MAX_SIZE = 100;

    private static final String TIEBREAKER_FIELD = "id";

    private PageRequestFactory() {
    }

    /**
     * @param page        requested page or {@code null} for the default
     * @param size        requested page size or {@code null} for the default
     * @param sort        raw {@code field,asc|desc} values in request order, or {@code null}
     * @param allowedSort fields this endpoint permits
     * @param defaultSort mandatory stable default, for example {@code Sort.by("name").and(Sort.by("id"))}
     */
    public static Pageable create(
            Integer page,
            Integer size,
            List<String> sort,
            Set<String> allowedSort,
            Sort defaultSort) {

        Objects.requireNonNull(allowedSort, "allowedSort");
        Objects.requireNonNull(defaultSort, "defaultSort");
        if (defaultSort.isUnsorted()) {
            throw new IllegalArgumentException("defaultSort must define a stable order");
        }

        int resolvedPage = page == null ? DEFAULT_PAGE : page;
        int resolvedSize = size == null ? DEFAULT_SIZE : size;

        if (resolvedPage < 0) {
            throw new ValidationException("page", "page must be zero or greater.");
        }
        if (resolvedSize < 1 || resolvedSize > MAX_SIZE) {
            throw new ValidationException(
                    "size", "size must be between 1 and " + MAX_SIZE + ".");
        }

        Sort resolvedSort = resolveSort(sort, allowedSort);
        if (resolvedSort.isUnsorted()) {
            resolvedSort = defaultSort;
        }

        return PageRequest.of(resolvedPage, resolvedSize, withTiebreaker(resolvedSort));
    }

    private static Sort resolveSort(List<String> sort, Set<String> allowedSort) {
        if (sort == null || sort.isEmpty()) {
            return Sort.unsorted();
        }

        List<Sort.Order> orders = new ArrayList<>();
        for (String raw : sort) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String[] parts = raw.trim().split(",");
            if (parts.length > 2) {
                throw new ValidationException(
                        "sort", "sort must use the form field,asc|desc.");
            }

            String field = parts[0].trim();
            if (!allowedSort.contains(field)) {
                throw new ValidationException(
                        "sort", "sorting by '" + field + "' is not supported.");
            }
            orders.add(new Sort.Order(direction(parts), field));
        }
        return orders.isEmpty() ? Sort.unsorted() : Sort.by(orders);
    }

    private static Sort.Direction direction(String[] parts) {
        if (parts.length == 1) {
            return Sort.Direction.ASC;
        }
        String rawDirection = parts[1].trim();
        if ("asc".equalsIgnoreCase(rawDirection)) {
            return Sort.Direction.ASC;
        }
        if ("desc".equalsIgnoreCase(rawDirection)) {
            return Sort.Direction.DESC;
        }
        throw new ValidationException("sort", "sort direction must be 'asc' or 'desc'.");
    }

    private static Sort withTiebreaker(Sort sort) {
        boolean hasTiebreaker = sort.stream()
                .anyMatch(order -> TIEBREAKER_FIELD.equals(order.getProperty()));
        return hasTiebreaker ? sort : sort.and(Sort.by(Sort.Order.asc(TIEBREAKER_FIELD)));
    }
}
