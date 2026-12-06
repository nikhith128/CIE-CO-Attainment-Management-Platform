package com.cie.attainment.common.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

class SqlSortTest {

    private static final Map<String, String> COLUMNS = Map.of(
            "id", "t.id",
            "name", "t.name",
            "createdAt", "t.created_at");

    @Test
    void mapsValidatedSortOrdersToSqlColumns() {
        PageRequest pageable = PageRequest.of(
                0, 25, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id")));

        assertThat(SqlSort.orderBy(pageable, COLUMNS))
                .isEqualTo(" ORDER BY t.created_at DESC, t.id ASC");
    }

    @Test
    void fallsBackToIdAscendingWhenUnsorted() {
        PageRequest pageable = PageRequest.of(0, 25, Sort.unsorted());

        assertThat(SqlSort.orderBy(pageable, COLUMNS)).isEqualTo(" ORDER BY t.id ASC");
    }

    @Test
    void rejectsUnmappedSortProperty() {
        PageRequest pageable = PageRequest.of(0, 25, Sort.by("unknownField"));

        assertThatThrownBy(() -> SqlSort.orderBy(pageable, COLUMNS))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("unknownField");
    }

    @Test
    void requiresIdMappingWhenUnsorted() {
        PageRequest pageable = PageRequest.of(0, 25, Sort.unsorted());

        assertThatThrownBy(() -> SqlSort.orderBy(pageable, Map.of("name", "t.name")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("id");
    }
}
