package com.cie.attainment.common.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cie.attainment.common.error.ValidationException;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

class PageRequestFactoryTest {

    private static final Set<String> ALLOWED = Set.of("id", "code", "name", "createdAt");
    private static final Sort DEFAULT_SORT = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id"));

    @Test
    void appliesDocumentedDefaults() {
        Pageable pageable = PageRequestFactory.create(null, null, null, ALLOWED, DEFAULT_SORT);

        assertThat(pageable.getPageNumber()).isZero();
        assertThat(pageable.getPageSize()).isEqualTo(25);
        assertThat(pageable.getSort()).containsExactly(
                Sort.Order.desc("createdAt"), Sort.Order.asc("id"));
    }

    @Test
    void acceptsClientSortAndAddsAStableTiebreaker() {
        Pageable pageable = PageRequestFactory.create(
                2, 50, List.of("name,desc"), ALLOWED, DEFAULT_SORT);

        assertThat(pageable.getPageNumber()).isEqualTo(2);
        assertThat(pageable.getPageSize()).isEqualTo(50);
        assertThat(pageable.getSort()).containsExactly(
                Sort.Order.desc("name"), Sort.Order.asc("id"));
    }

    @Test
    void defaultsASortFieldToAscending() {
        Pageable pageable = PageRequestFactory.create(
                0, 10, List.of("code"), ALLOWED, DEFAULT_SORT);

        assertThat(pageable.getSort()).containsExactly(
                Sort.Order.asc("code"), Sort.Order.asc("id"));
    }

    @Test
    void doesNotDuplicateAnExistingTiebreaker() {
        Pageable pageable = PageRequestFactory.create(
                0, 10, List.of("name,asc", "id,desc"), ALLOWED, DEFAULT_SORT);

        assertThat(pageable.getSort()).containsExactly(
                Sort.Order.asc("name"), Sort.Order.desc("id"));
    }

    @Test
    void rejectsANegativePage() {
        assertThatThrownBy(() -> PageRequestFactory.create(-1, 10, null, ALLOWED, DEFAULT_SORT))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("page");
    }

    @Test
    void rejectsAZeroSize() {
        assertThatThrownBy(() -> PageRequestFactory.create(0, 0, null, ALLOWED, DEFAULT_SORT))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("size");
    }

    @Test
    void rejectsASizeAboveTheMaximum() {
        assertThatThrownBy(() -> PageRequestFactory.create(0, 101, null, ALLOWED, DEFAULT_SORT))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("size");
    }

    @Test
    void acceptsTheMaximumSize() {
        Pageable pageable = PageRequestFactory.create(0, 100, null, ALLOWED, DEFAULT_SORT);

        assertThat(pageable.getPageSize()).isEqualTo(100);
    }

    @Test
    void rejectsASortFieldOutsideTheAllowList() {
        assertThatThrownBy(() -> PageRequestFactory.create(
                0, 10, List.of("passwordHash,asc"), ALLOWED, DEFAULT_SORT))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("not supported");
    }

    @Test
    void rejectsAnInvalidSortDirection() {
        assertThatThrownBy(() -> PageRequestFactory.create(
                0, 10, List.of("name,sideways"), ALLOWED, DEFAULT_SORT))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("asc");
    }

    @Test
    void rejectsMalformedSortExpressions() {
        assertThatThrownBy(() -> PageRequestFactory.create(
                0, 10, List.of("name,asc,extra"), ALLOWED, DEFAULT_SORT))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("field,asc|desc");
    }

    @Test
    void requiresAStableDefaultSort() {
        assertThatThrownBy(() -> PageRequestFactory.create(
                0, 10, null, ALLOWED, Sort.unsorted()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
