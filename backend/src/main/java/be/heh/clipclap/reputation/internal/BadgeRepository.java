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
