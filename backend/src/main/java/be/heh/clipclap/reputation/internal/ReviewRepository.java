package be.heh.clipclap.reputation.internal;

import be.heh.clipclap.reputation.CreatorReviews.PublicReview;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Repository
class ReviewRepository {

    private final JdbcClient jdbc;

    ReviewRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Rejouable : un même passage à Terminée reçu deux fois ne crée qu'une ligne. */
    void insertReviewable(long bookingId, long clientId, long creatorId, Instant completedAt) {
        jdbc.sql("""
                INSERT INTO reviewable_bookings (booking_id, client_id, creator_id, completed_at)
                VALUES (:bookingId, :clientId, :creatorId, :completedAt)
                ON CONFLICT (booking_id) DO NOTHING
                """)
                .param("bookingId", bookingId)
                .param("clientId", clientId)
                .param("creatorId", creatorId)
                .param("completedAt", toUtc(completedAt))
                .update();
    }

    /** Vide si la réservation n'est pas terminée ou appartient à un autre client. */
    Optional<Instant> findCompletedAt(long bookingId, long clientId) {
        return jdbc.sql("SELECT completed_at FROM reviewable_bookings WHERE booking_id = :bookingId AND client_id = :clientId")
                .param("bookingId", bookingId)
                .param("clientId", clientId)
                .query((rs, n) -> toInstant(rs.getTimestamp("completed_at")))
                .optional();
    }

    /** Réservations terminées du client, sans avis, dont la fin est postérieure à {@code completedAfter}. */
    List<ReviewableBooking> findReviewableWithoutReview(long clientId, Instant completedAfter, Duration delay) {
        return jdbc.sql("""
                SELECT rb.booking_id, rb.client_id, rb.creator_id, rb.completed_at
                FROM reviewable_bookings rb
                WHERE rb.client_id = :clientId
                  AND rb.completed_at >= :completedAfter
                  AND rb.moderated_at IS NULL
                  AND NOT EXISTS (SELECT 1 FROM reviews r WHERE r.booking_id = rb.booking_id)
                ORDER BY rb.completed_at DESC
                """)
                .param("clientId", clientId)
                .param("completedAfter", toUtc(completedAfter))
                .query((rs, n) -> {
                    Instant completedAt = toInstant(rs.getTimestamp("completed_at"));
                    return new ReviewableBooking(rs.getLong("booking_id"), rs.getLong("client_id"),
                            rs.getLong("creator_id"), completedAt, completedAt.plus(delay));
                })
                .list();
    }

    boolean existsForBooking(long bookingId) {
        return jdbc.sql("SELECT COUNT(*) FROM reviews WHERE booking_id = :bookingId")
                .param("bookingId", bookingId)
                .query(Long.class)
                .single() > 0;
    }

    Review create(long bookingId, int rating, String comment) {
        long id = jdbc.sql("""
                INSERT INTO reviews (booking_id, rating, comment)
                VALUES (:bookingId, :rating, :comment)
                RETURNING id
                """)
                .param("bookingId", bookingId)
                .param("rating", rating)
                .param("comment", comment)
                .query(Long.class)
                .single();
        return findById(id).orElseThrow();
    }

    /** Faux si l'avis n'existe pas ou a été écrit par un autre client. */
    boolean update(long reviewId, long clientId, int rating, String comment, Instant updatedAt) {
        return jdbc.sql("""
                UPDATE reviews r SET rating = :rating, comment = :comment, updated_at = :updatedAt
                FROM reviewable_bookings rb
                WHERE r.id = :id AND rb.booking_id = r.booking_id AND rb.client_id = :clientId
                """)
                .param("rating", rating)
                .param("comment", comment)
                .param("updatedAt", toUtc(updatedAt))
                .param("id", reviewId)
                .param("clientId", clientId)
                .update() == 1;
    }

    boolean isModerated(long bookingId) {
        return jdbc.sql("SELECT moderated_at IS NOT NULL FROM reviewable_bookings WHERE booking_id = :bookingId")
                .param("bookingId", bookingId)
                .query(Boolean.class)
                .optional()
                .orElse(false);
    }

    /** Supprime l'avis et marque sa réservation comme modérée (#48) ; faux si l'avis n'existe pas. */
    boolean deleteByModeration(long reviewId, Instant moderatedAt) {
        Optional<Long> bookingId = jdbc.sql("DELETE FROM reviews WHERE id = :id RETURNING booking_id")
                .param("id", reviewId)
                .query(Long.class)
                .optional();
        bookingId.ifPresent(id -> jdbc.sql("UPDATE reviewable_bookings SET moderated_at = :at WHERE booking_id = :id")
                .param("at", toUtc(moderatedAt))
                .param("id", id)
                .update());
        return bookingId.isPresent();
    }

    /** Faux si l'avis n'existe pas ou a été écrit par un autre client. */
    boolean delete(long reviewId, long clientId) {
        return jdbc.sql("""
                DELETE FROM reviews r
                USING reviewable_bookings rb
                WHERE r.id = :id AND rb.booking_id = r.booking_id AND rb.client_id = :clientId
                """)
                .param("id", reviewId)
                .param("clientId", clientId)
                .update() == 1;
    }

    long countCompleted() {
        return jdbc.sql("SELECT COUNT(*) FROM reviewable_bookings").query(Long.class).single();
    }

    /** {@code null} sans aucun avis ; les avis des créateurs exclus (suspendus) ne comptent pas. */
    Double averageRating(Set<Long> excludedCreatorIds) {
        String sql = "SELECT AVG(r.rating) FROM reviews r JOIN reviewable_bookings rb ON rb.booking_id = r.booking_id";
        var requete = excludedCreatorIds.isEmpty()
                ? jdbc.sql(sql)
                : jdbc.sql(sql + " WHERE rb.creator_id NOT IN (:excluded)").param("excluded", excludedCreatorIds);
        return requete
                .query((rs, n) -> {
                    double moyenne = rs.getDouble(1);
                    return rs.wasNull() ? null : moyenne;
                })
                .list().get(0);
    }

    Optional<Review> findById(long reviewId) {
        return jdbc.sql(SELECT_REVIEW + " WHERE r.id = :id")
                .param("id", reviewId)
                .query(ReviewRepository::mapReview)
                .optional();
    }

    List<Review> findByClient(long clientId) {
        return jdbc.sql(SELECT_REVIEW + " WHERE rb.client_id = :clientId ORDER BY r.created_at DESC, r.id DESC")
                .param("clientId", clientId)
                .query(ReviewRepository::mapReview)
                .list();
    }

    List<PublicReview> findPublicByCreator(long creatorId) {
        return jdbc.sql(SELECT_REVIEW + " WHERE rb.creator_id = :creatorId ORDER BY r.created_at DESC, r.id DESC")
                .param("creatorId", creatorId)
                .query((rs, n) -> {
                    Review review = mapReview(rs, n);
                    return new PublicReview(review.id(), review.rating(), review.comment(), review.createdAt(),
                            review.updatedAt());
                })
                .list();
    }

    private static final String SELECT_REVIEW = """
            SELECT r.id, r.booking_id, rb.creator_id, r.rating, r.comment, r.created_at, r.updated_at
            FROM reviews r
            JOIN reviewable_bookings rb ON rb.booking_id = r.booking_id
            """;

    private static Review mapReview(ResultSet rs, int rowNum) throws SQLException {
        return new Review(
                rs.getLong("id"),
                rs.getLong("booking_id"),
                rs.getLong("creator_id"),
                rs.getInt("rating"),
                rs.getString("comment"),
                toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("updated_at")));
    }

    private static Instant toInstant(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }

    private static OffsetDateTime toUtc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
