package be.heh.clipclap.moderation.internal;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Repository
class ReportRepository {

    private final JdbcClient jdbc;

    ReportRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Signalements regroupés par contenu, avant l'ajout de l'aperçu. */
    record Group(String targetType, long targetId, int reportCount, List<String> reasons, Instant lastReportedAt) {}

    Report create(long reporterId, String targetType, long targetId, String reason) {
        return jdbc.sql("""
                INSERT INTO reports (reporter_id, target_type, target_id, reason)
                VALUES (:reporterId, :targetType, :targetId, :reason)
                RETURNING id, target_type, target_id, reason, created_at
                """)
                .param("reporterId", reporterId)
                .param("targetType", targetType)
                .param("targetId", targetId)
                .param("reason", reason)
                .query((rs, n) -> new Report(rs.getLong("id"), rs.getString("target_type"), rs.getLong("target_id"),
                        rs.getString("reason"), toInstant(rs.getTimestamp("created_at"))))
                .single();
    }

    boolean exists(long reporterId, String targetType, long targetId) {
        return jdbc.sql("""
                SELECT COUNT(*) FROM reports
                WHERE reporter_id = :reporterId AND target_type = :targetType AND target_id = :targetId
                """)
                .param("reporterId", reporterId)
                .param("targetType", targetType)
                .param("targetId", targetId)
                .query(Long.class)
                .single() > 0;
    }

    /** Clôture les signalements ouverts d'un contenu (#48) ; renvoie leur nombre. */
    int resolveOpen(String targetType, long targetId, String resolution, long adminId) {
        return jdbc.sql("""
                UPDATE reports SET resolved_at = now(), resolution = :resolution, resolved_by = :adminId
                WHERE target_type = :targetType AND target_id = :targetId AND resolved_at IS NULL
                """)
                .param("resolution", resolution)
                .param("adminId", adminId)
                .param("targetType", targetType)
                .param("targetId", targetId)
                .update();
    }

    boolean hasOpen(String targetType, long targetId) {
        return jdbc.sql("""
                SELECT COUNT(*) FROM reports
                WHERE target_type = :targetType AND target_id = :targetId AND resolved_at IS NULL
                """)
                .param("targetType", targetType)
                .param("targetId", targetId)
                .query(Long.class)
                .single() > 0;
    }

    /** Signalements ouverts, du contenu le plus récemment signalé au plus ancien ; dans chaque groupe, motifs du plus récent au plus ancien. */
    List<Group> findGroups() {
        record Row(String targetType, long targetId, String reason, Instant createdAt) {}
        List<Row> rows = jdbc.sql("""
                SELECT target_type, target_id, reason, created_at FROM reports
                WHERE resolved_at IS NULL
                ORDER BY MAX(created_at) OVER (PARTITION BY target_type, target_id) DESC,
                         target_type, target_id, created_at DESC, id DESC
                """)
                .query((rs, n) -> new Row(rs.getString("target_type"), rs.getLong("target_id"),
                        rs.getString("reason"), toInstant(rs.getTimestamp("created_at"))))
                .list();

        Map<String, List<Row>> parContenu = new LinkedHashMap<>();
        for (Row row : rows) {
            parContenu.computeIfAbsent(row.targetType() + ":" + row.targetId(), k -> new ArrayList<>()).add(row);
        }
        List<Group> groups = new ArrayList<>();
        for (List<Row> signalements : parContenu.values()) {
            Row dernier = signalements.get(0);
            List<String> reasons = signalements.stream().map(Row::reason).filter(Objects::nonNull).toList();
            groups.add(new Group(dernier.targetType(), dernier.targetId(), signalements.size(), reasons,
                    dernier.createdAt()));
        }
        return groups;
    }

    private static Instant toInstant(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}
