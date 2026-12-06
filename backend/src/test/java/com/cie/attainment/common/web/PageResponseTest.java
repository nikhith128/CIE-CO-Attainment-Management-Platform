package com.cie.attainment.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

class PageResponseTest {

    @Test
    void adaptsASpringPageIntoTheDocumentedShape() {
        var springPage = new PageImpl<>(
                List.of("A", "B"), PageRequest.of(1, 2), 5);

        PageResponse<String> response = PageResponse.from(springPage);

        assertThat(response.data()).containsExactly("A", "B");
        assertThat(response.page().page()).isEqualTo(1);
        assertThat(response.page().size()).isEqualTo(2);
        assertThat(response.page().totalElements()).isEqualTo(5);
        assertThat(response.page().totalPages()).isEqualTo(3);
        assertThat(response.page().first()).isFalse();
        assertThat(response.page().last()).isFalse();
        assertThat(response.meta().timestamp()).isNotNull();
    }

    @Test
    void reportsAnEmptyPageWithoutSpecialCasing() {
        var springPage = new PageImpl<String>(List.of(), PageRequest.of(0, 25), 0);

        PageResponse<String> response = PageResponse.from(springPage);

        assertThat(response.data()).isEmpty();
        assertThat(response.page().totalElements()).isZero();
        assertThat(response.page().totalPages()).isZero();
        assertThat(response.page().first()).isTrue();
        assertThat(response.page().last()).isTrue();
    }

    @Test
    void defensiveCopiesTheDataList() {
        var data = new java.util.ArrayList<>(List.of("A"));

        PageResponse<String> response = new PageResponse<>(
                data,
                new PageResponse.PageMeta(0, 25, 1, 1, true, true),
                new PageResponse.Meta("cid", java.time.Instant.now()));

        data.add("B");
        assertThat(response.data()).containsExactly("A");
    }
}
