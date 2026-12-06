package com.cie.attainment.configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;

@ExtendWith(MockitoExtension.class)
class JdbcCalculationPolicyRepositoryTest {

    @Mock
    private NamedParameterJdbcTemplate jdbc;

    @Test
    @SuppressWarnings("unchecked")
    void findPageSupportsControllerDefaultSortAndStatusFilter() {
        JdbcCalculationPolicyRepository repository =
                new JdbcCalculationPolicyRepository(jdbc, new ObjectMapper());
        when(jdbc.query(anyString(), any(SqlParameterSource.class), any(RowMapper.class)))
                .thenReturn(List.of());
        when(jdbc.queryForObject(anyString(), any(SqlParameterSource.class), eq(Long.class)))
                .thenReturn(0L);

        PageRequest pageable = PageRequest.of(
                0, 25, Sort.by(Sort.Order.desc("versionNo"), Sort.Order.asc("id")));

        Page<CalculationPolicyVersion> page = repository.findPage(
                UUID.randomUUID(), PolicyStatus.APPROVED, pageable);

        assertThat(page.getContent()).isEmpty();
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).query(sql.capture(), any(SqlParameterSource.class), any(RowMapper.class));
        assertThat(sql.getValue())
                .contains("AND status = :status")
                .contains("ORDER BY version_no DESC, id ASC");
    }

    @Test
    @SuppressWarnings("unchecked")
    void overlapQueryUsesExplicitDateCastOrInfinityLiteralNeverUntypedNull() {
        JdbcCalculationPolicyRepository repository =
                new JdbcCalculationPolicyRepository(jdbc, new ObjectMapper());
        when(jdbc.query(anyString(), any(SqlParameterSource.class), any(RowMapper.class)))
                .thenReturn(List.of());

        repository.findOverlappingApprovedIds(
                UUID.randomUUID(), UUID.randomUUID(), LocalDate.of(2026, 8, 1), null);
        repository.findOverlappingApprovedIds(
                UUID.randomUUID(),
                UUID.randomUUID(),
                LocalDate.of(2026, 8, 1),
                LocalDate.of(2027, 5, 31));

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc, org.mockito.Mockito.times(2))
                .query(sql.capture(), any(SqlParameterSource.class), any(RowMapper.class));
        assertThat(sql.getAllValues().get(0)).contains("'infinity'::date");
        assertThat(sql.getAllValues().get(1)).contains("CAST(:effectiveTo AS date)");
    }
}
