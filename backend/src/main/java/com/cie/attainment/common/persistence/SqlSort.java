package com.cie.attainment.common.persistence;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Maps a validated {@link Pageable} sort to an explicit {@code ORDER BY} fragment.
 *
 * <p>{@code PageRequestFactory} has already rejected fields outside an endpoint's allow-list. This
 * helper is the second guard: a property with no column mapping is a programming error, not a
 * client error, so it throws {@link IllegalArgumentException} rather than falling back to an
 * unvalidated column. Only mapped identifiers are ever concatenated into SQL.</p>
 */
public final class SqlSort {

    private SqlSort() {
    }

    /**
     * @param pageable a pageable built by {@code PageRequestFactory}
     * @param columns  allowed property name to SQL expression, including {@code id}
     * @return an {@code ORDER BY} clause beginning with a space
     */
    public static String orderBy(Pageable pageable, Map<String, String> columns) {
        Objects.requireNonNull(pageable, "pageable");
        Objects.requireNonNull(columns, "columns");

        List<String> parts = new ArrayList<>();
        for (Sort.Order order : pageable.getSort()) {
            String column = columns.get(order.getProperty());
            if (column == null) {
                throw new IllegalArgumentException(
                        "No SQL column is mapped for sort property '" + order.getProperty() + "'");
            }
            parts.add(column + (order.isAscending() ? " ASC" : " DESC"));
        }

        if (parts.isEmpty()) {
            String id = columns.get("id");
            if (id == null) {
                throw new IllegalArgumentException("The sort column map must include 'id'");
            }
            parts.add(id + " ASC");
        }

        return " ORDER BY " + String.join(", ", parts);
    }
}
