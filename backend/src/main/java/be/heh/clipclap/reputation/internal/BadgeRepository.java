package be.heh.clipclap.reputation.internal;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;

@Repository
class BadgeRepository {

    /** Nombre d'avis et note moyenne exacte (non arrondie), {@code null} sans avis. */
    record ReviewStats(long count, BigDecimal average) {}

    private final JdbcClient jdbc;

    BadgeRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Prestations terminées du créateur ; un pack compte une prestation par créneau. */
    long countCompleted(long creatorId) {
        return jdbc.sql("SELECT COUNT(*) FROM reviewable_bookings WHERE creator_id = :creatorId")
                .param("creatorId", creatorId)
                .query(Long.class)
                .single();
    }

    /**
     * Délai moyen de réponse du créateur en heures (#51), même mesure que le délai moyen de
     * l'accueil (#163) : demandes confirmées ou refusées seulement, {@code null} sans réponse.
     */
    Double averageResponseHours(long creatorId) {
        return jdbc.sql("""
                SELECT AVG(EXTRACT(EPOCH FROM (responded_at - requested_at))) / 3600.0
                FROM booking_responses
                WHERE creator_id = :creatorId AND responded_at IS NOT NULL
                """)
                .param("creatorId", creatorId)
                .query((rs, n) -> {
                    double heures = rs.getDouble(1);
                    return rs.wasNull() ? null : heures;
                })
                .list().get(0);
    }

    ReviewStats reviewStats(long creatorId) {
        return jdbc.sql("""
                SELECT COUNT(*) AS total, AVG(r.rating) AS average
                FROM reviews r
                JOIN reviewable_bookings rb ON rb.booking_id = r.booking_id
                WHERE rb.creator_id = :creatorId
                """)
                .param("creatorId", creatorId)
                .query((rs, n) -> new ReviewStats(rs.getLong("total"), rs.getBigDecimal("average")))
                .single();
    }
}
