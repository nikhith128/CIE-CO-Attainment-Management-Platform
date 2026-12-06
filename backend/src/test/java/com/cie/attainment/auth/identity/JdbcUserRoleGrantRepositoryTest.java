package com.cie.attainment.auth.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

@ExtendWith(MockitoExtension.class)
class JdbcUserRoleGrantRepositoryTest {

    @Mock
    private NamedParameterJdbcTemplate jdbc;

    @Test
    @SuppressWarnings("unchecked")
    void findActiveGrantsQueriesBothUserRolesAndCourseFacultyAssignments() {
        JdbcUserRoleGrantRepository repository = new JdbcUserRoleGrantRepository(jdbc);
        UUID courseId = UUID.randomUUID();
        UUID sectionId = UUID.randomUUID();
        UserRoleGrant courseGrant = new UserRoleGrant(
                "COURSE_FACULTY", ScopeType.SECTION, null, courseId, sectionId);
        when(jdbc.query(anyString(), anyMap(), org.mockito.ArgumentMatchers.any(RowMapper.class)))
                .thenReturn(List.of(courseGrant));

        List<UserRoleGrant> grants = repository.findActiveGrants(UUID.randomUUID());

        assertThat(grants).containsExactly(courseGrant);
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).query(sql.capture(), anyMap(),
                org.mockito.ArgumentMatchers.any(RowMapper.class));
        assertThat(sql.getValue())
                .contains("FROM user_role ur")
                .contains("UNION")
                .contains("FROM course_faculty cf");
    }
}
