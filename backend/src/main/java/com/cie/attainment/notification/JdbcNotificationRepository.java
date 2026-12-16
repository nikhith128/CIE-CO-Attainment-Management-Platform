package com.cie.attainment.notification;

import com.cie.attainment.common.persistence.SqlSort;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcNotificationRepository implements NotificationRepository {

    private static final String COLUMNS =
            "id, institution_id, user_id, type, title, body, entity_type, entity_id,"
                    + " dedupe_key, read_at, created_at, updated_at";

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "id", "id",
            "createdAt", "created_at",
            "readAt", "read_at");

    private static final RowMapper<Notification> ROW_MAPPER = JdbcNotificationRepository::mapRow;

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcNotificationRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Page<Notification> findPageByUser(
            UUID institutionId, UUID userId, boolean unreadOnly, Pageable pageable) {
        StringBuilder where = new StringBuilder(
                " FROM notifications"
                        + " WHERE institution_id = :institutionId"
                        + "   AND user_id = :userId"
                        + "   AND deleted_at IS NULL");
        if (unreadOnly) {
            where.append(" AND read_at IS NULL");
        }
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("institutionId", institutionId)
                .addValue("userId", userId)
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());

        List<Notification> rows = jdbc.query(
                "SELECT " + COLUMNS + where + SqlSort.orderBy(pageable, SORT_COLUMNS)
                        + " LIMIT :limit OFFSET :offset",
                params,
                ROW_MAPPER);
        long total = Objects.requireNonNullElse(
                jdbc.queryForObject("SELECT count(*)" + where, params, Long.class), 0L);
        return new PageImpl<>(rows, pageable, total);
    }

    @Override
    public long countUnread(UUID institutionId, UUID userId) {
        Long count = jdbc.queryForObject(
                "SELECT count(*) FROM notifications"
                        + " WHERE institution_id = :institutionId"
                        + "   AND user_id = :userId"
                        + "   AND read_at IS NULL"
                        + "   AND deleted_at IS NULL",
                new MapSqlParameterSource("institutionId", institutionId).addValue("userId", userId),
                Long.class);
        return count == null ? 0L : count;
    }

    @Override
    public Optional<Notification> findByIdForUser(UUID institutionId, UUID userId, UUID id) {
        List<Notification> rows = jdbc.query(
                "SELECT " + COLUMNS + " FROM notifications"
                        + " WHERE id = :id"
                        + "   AND institution_id = :institutionId"
                        + "   AND user_id = :userId"
                        + "   AND deleted_at IS NULL",
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("institutionId", institutionId)
                        .addValue("userId", userId),
                ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public int markRead(UUID institutionId, UUID userId, UUID id, Instant readAt) {
        return jdbc.update(
                "UPDATE notifications"
                        + " SET read_at = COALESCE(read_at, :readAt),"
                        + "     updated_by = :userId"
                        + " WHERE id = :id"
                        + "   AND institution_id = :institutionId"
                        + "   AND user_id = :userId"
                        + "   AND deleted_at IS NULL",
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("institutionId", institutionId)
                        .addValue("userId", userId)
                        .addValue("readAt", Timestamp.from(readAt)));
    }

    @Override
    public int markAllRead(UUID institutionId, UUID userId, Instant readAt) {
        return jdbc.update(
                "UPDATE notifications"
                        + " SET read_at = :readAt,"
                        + "     updated_by = :userId"
                        + " WHERE institution_id = :institutionId"
                        + "   AND user_id = :userId"
                        + "   AND read_at IS NULL"
                        + "   AND deleted_at IS NULL",
                new MapSqlParameterSource()
                        .addValue("institutionId", institutionId)
                        .addValue("userId", userId)
                        .addValue("readAt", Timestamp.from(readAt)));
    }

    @Override
    public Optional<UUID> insert(Notification notification, UUID actorId) {
        String sql = notification.dedupeKey() == null
                ? "INSERT INTO notifications (id, institution_id, user_id, type, title, body,"
                        + " entity_type, entity_id, dedupe_key, updated_by)"
                        + " VALUES (:id, :institutionId, :userId, :type, :title, :body,"
                        + " :entityType, :entityId, :dedupeKey, :actorId)"
                : "INSERT INTO notifications (id, institution_id, user_id, type, title, body,"
                        + " entity_type, entity_id, dedupe_key, updated_by)"
                        + " VALUES (:id, :institutionId, :userId, :type, :title, :body,"
                        + " :entityType, :entityId, :dedupeKey, :actorId)"
                        + " ON CONFLICT (user_id, dedupe_key) WHERE dedupe_key IS NOT NULL AND deleted_at IS NULL DO NOTHING";

        int inserted = jdbc.update(
                sql,
                new MapSqlParameterSource()
                        .addValue("id", notification.id())
                        .addValue("institutionId", notification.institutionId())
                        .addValue("userId", notification.userId())
                        .addValue("type", notification.type())
                        .addValue("title", notification.title())
                        .addValue("body", notification.body(), Types.VARCHAR)
                        .addValue("entityType", notification.entityType(), Types.VARCHAR)
                        .addValue("entityId", notification.entityId(), Types.OTHER)
                        .addValue("dedupeKey", notification.dedupeKey(), Types.VARCHAR)
                        .addValue("actorId", actorId, Types.OTHER));
        return inserted > 0 ? Optional.of(notification.id()) : Optional.empty();
    }

    private static Notification mapRow(ResultSet rs, int rowNum) throws SQLException {
        Timestamp readAt = rs.getTimestamp("read_at");
        return new Notification(
                rs.getObject("id", UUID.class),
                rs.getObject("institution_id", UUID.class),
                rs.getObject("user_id", UUID.class),
                rs.getString("type"),
                rs.getString("title"),
                rs.getString("body"),
                rs.getString("entity_type"),
                rs.getObject("entity_id", UUID.class),
                rs.getString("dedupe_key"),
                readAt == null ? null : readAt.toInstant(),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant());
    }
}
