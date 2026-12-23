package be.heh.clipclap.reputation.internal;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Set;

/** Demandes de réservation et réponses des créateurs (#163), pour le délai moyen de réponse. */
@Repository
class BookingResponseRepository {

    private final JdbcClient jdbc;

    BookingResponseRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Rejouable : une même création reçue deux fois ne crée qu'une ligne. */
    void insertRequest(long bookingId, long creatorId, Instant requestedAt) {
        jdbc.sql("""
                INSERT INTO booking_responses (booking_id, creator_id, requested_at)
                VALUES (:bookingId, :creatorId, :requestedAt)
                ON CONFLICT (booking_id) DO NOTHING
                """)
                .param("bookingId", bookingId)
                .param("creatorId", creatorId)
                .param("requestedAt", OffsetDateTime.ofInstant(requestedAt, ZoneOffset.UTC))
                .update();
    }

    /** Seule la première réponse compte ; sans demande connue (réservation antérieure), rien n'est noté. */
    void recordResponse(long bookingId, Instant respondedAt) {
        jdbc.sql("""
                UPDATE booking_responses SET responded_at = :respondedAt
                WHERE booking_id = :bookingId AND responded_at IS NULL
                """)
                .param("bookingId", bookingId)
                .param("respondedAt", OffsetDateTime.ofInstant(respondedAt, ZoneOffset.UTC))
                .update();
    }

    /**
     * {@code null} tant qu'aucune demande n'a reçu de réponse. Chaque réservation compte pour une
     * demande, y compris chaque créneau d'un pack ; les créateurs exclus (suspendus) ne comptent pas.
     */
    Double averageResponseHours(Set<Long> excludedCreatorIds) {
        String sql = """
                SELECT AVG(EXTRACT(EPOCH FROM (responded_at - requested_at))) / 3600.0
                FROM booking_responses
                WHERE responded_at IS NOT NULL
                """;
        var requete = excludedCreatorIds.isEmpty()
                ? jdbc.sql(sql)
                : jdbc.sql(sql + " AND creator_id NOT IN (:excluded)").param("excluded", excludedCreatorIds);
        return requete
                .query((rs, n) -> {
                    double heures = rs.getDouble(1);
                    return rs.wasNull() ? null : heures;
                })
                .list().get(0);
    }
}
