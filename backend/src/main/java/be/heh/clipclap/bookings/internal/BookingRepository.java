package be.heh.clipclap.bookings.internal;

import be.heh.clipclap.bookings.Booking;
import be.heh.clipclap.bookings.BookingStatusChange;
import be.heh.clipclap.offerings.BookedPeriod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
class BookingRepository {

    private final JdbcClient jdbc;

    BookingRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Booking create(long clientId, long creatorId, long offeringId, long slotId, BigDecimal totalPrice) {
        return create(clientId, creatorId, offeringId, slotId, totalPrice, null);
    }

    /** Variante groupée (#41) : {@code packId} rattache ce créneau au pack qui l'a créé. */
    Booking create(long clientId, long creatorId, long offeringId, long slotId, BigDecimal totalPrice, Long packId) {
        return jdbc.sql("""
                INSERT INTO bookings (client_id, creator_id, offering_id, slot_id, total_price, booking_pack_id)
                VALUES (:clientId, :creatorId, :offeringId, :slotId, :totalPrice, :packId)
                RETURNING *
                """)
                .param("clientId", clientId)
                .param("creatorId", creatorId)
                .param("offeringId", offeringId)
                .param("slotId", slotId)
                .param("totalPrice", totalPrice)
                .param("packId", packId)
                .query(BookingRepository::mapBooking)
                .single();
    }

    /** Pack d'une réservation multiple (#41) : ce que les bookings créés ensemble ont en commun. */
    long createPack(long clientId, long creatorId, long offeringId) {
        return jdbc.sql("""
                INSERT INTO booking_packs (client_id, creator_id, offering_id)
                VALUES (:clientId, :creatorId, :offeringId)
                RETURNING id
                """)
                .param("clientId", clientId)
                .param("creatorId", creatorId)
                .param("offeringId", offeringId)
                .query(Long.class)
                .single();
    }

    /** Pour {@link be.heh.clipclap.offerings.OfferingUsageChecker} : prestation liée à une réservation active. */
    boolean existsActiveForOffering(long offeringId) {
        return Boolean.TRUE.equals(jdbc.sql("""
                SELECT EXISTS(
                    SELECT 1 FROM bookings
                    WHERE offering_id = :offeringId AND status IN ('EN_ATTENTE', 'CONFIRMEE')
                )
                """)
                .param("offeringId", offeringId)
                .query(Boolean.class)
                .single());
    }

    /** Pour {@link be.heh.clipclap.offerings.SlotUsageChecker} : créneau lié à une réservation active. */
    boolean existsActiveForSlot(long slotId) {
        return Boolean.TRUE.equals(jdbc.sql("""
                SELECT EXISTS(
                    SELECT 1 FROM bookings
                    WHERE slot_id = :slotId AND status IN ('EN_ATTENTE', 'CONFIRMEE')
                )
                """)
                .param("slotId", slotId)
                .query(Boolean.class)
                .single());
    }

    /**
     * Pour {@link be.heh.clipclap.offerings.BookedPeriodsProvider} : périodes actives (En
     * attente ou Confirmée) qui chevauchent [from, to) — une demande non encore traitée doit
     * aussi faire respecter la marge (#30, revue de #139) : #31 (accepter/refuser) ne referait
     * aucun contrôle de marge au moment de confirmer.
     */
    List<BookedPeriod> findActivePeriods(long creatorId, OffsetDateTime from, OffsetDateTime to) {
        return jdbc.sql("""
                SELECT s.starts_at, s.ends_at
                FROM bookings b
                JOIN availability_slots s ON s.id = b.slot_id
                WHERE b.creator_id = :creatorId AND b.status IN ('EN_ATTENTE', 'CONFIRMEE')
                  AND s.starts_at < :to AND s.ends_at > :from
                """)
                .param("creatorId", creatorId)
                .param("from", from)
                .param("to", to)
                .query((rs, rowNum) -> new BookedPeriod(
                        rs.getObject("starts_at", OffsetDateTime.class),
                        rs.getObject("ends_at", OffsetDateTime.class)))
                .list();
    }

    Optional<Booking> findById(long bookingId) {
        return jdbc.sql("SELECT * FROM bookings WHERE id = :bookingId")
                .param("bookingId", bookingId)
                .query(BookingRepository::mapBooking)
                .optional();
    }

    /** Demandes En attente créées au plus tard à cet instant (#36), pour l'expiration automatique. */
    List<Long> findEnAttenteCreeesAuPlusTard(OffsetDateTime seuil) {
        return jdbc.sql("SELECT id FROM bookings WHERE status = 'EN_ATTENTE' AND created_at <= :seuil")
                .param("seuil", seuil)
                .query(Long.class)
                .list();
    }

    /**
     * Demandes En attente dont le créneau a déjà commencé à cet instant (revue de #144 reprise sur
     * #150), pour l'expiration automatique. Sans jointure possible (créneau supprimé, #133), la
     * demande n'est pas renvoyée ici — elle reste soumise au seul délai de {@link #findEnAttenteCreeesAuPlusTard}.
     */
    List<Long> findEnAttenteCreneauCommenceAvant(OffsetDateTime maintenant) {
        return jdbc.sql("""
                SELECT b.id
                FROM bookings b
                JOIN availability_slots s ON s.id = b.slot_id
                WHERE b.status = 'EN_ATTENTE' AND s.starts_at <= :maintenant
                """)
                .param("maintenant", maintenant)
                .query(Long.class)
                .list();
    }

    /** Réservations reçues par ce créateur (#31), créneau croissant, sans créneau en dernier. */
    List<Booking> findByCreator(long creatorId) {
        return jdbc.sql("""
                SELECT b.*
                FROM bookings b
                LEFT JOIN availability_slots s ON s.id = b.slot_id
                WHERE b.creator_id = :creatorId
                ORDER BY s.starts_at ASC NULLS LAST
                """)
                .param("creatorId", creatorId)
                .query(BookingRepository::mapBooking)
                .list();
    }

    /** Réservations de ce client (#34), créneau croissant, sans créneau en dernier. */
    List<Booking> findByClient(long clientId) {
        return jdbc.sql("""
                SELECT b.*
                FROM bookings b
                LEFT JOIN availability_slots s ON s.id = b.slot_id
                WHERE b.client_id = :clientId
                ORDER BY s.starts_at ASC NULLS LAST
                """)
                .param("clientId", clientId)
                .query(BookingRepository::mapBooking)
                .list();
    }

    /**
     * Transition conditionnée par le statut lu : la condition {@code AND status = :statutActuel}
     * porte l'exclusion mutuelle jusque dans la requête, sans verrou explicite. Renvoie {@code false}
     * si aucune ligne n'a été modifiée, c'est-à-dire si le statut a déjà changé entre la lecture et
     * cette écriture (requête concurrente).
     */
    boolean updateStatusSiActuel(long bookingId, String statutActuel, String nouveauStatut) {
        return updateStatusSiActuel(bookingId, statutActuel, nouveauStatut, null);
    }

    /** Variante de {@link #updateStatusSiActuel(long, String, String)} qui fixe aussi le message de refus (#31). */
    boolean updateStatusSiActuel(long bookingId, String statutActuel, String nouveauStatut, String refusalMessage) {
        return updateStatusSiActuel(bookingId, statutActuel, nouveauStatut, refusalMessage, false);
    }

    /** Variante qui fixe aussi l'annulation tardive (#35), à moins de 48 h du créneau. */
    boolean updateStatusSiActuel(long bookingId, String statutActuel, String nouveauStatut, String refusalMessage,
                                  boolean lateCancellation) {
        int lignesModifiees = jdbc.sql("""
                UPDATE bookings SET status = :nouveauStatut, refusal_message = :refusalMessage,
                       late_cancellation = :lateCancellation
                WHERE id = :bookingId AND status = :statutActuel
                """)
                .param("nouveauStatut", nouveauStatut)
                .param("refusalMessage", refusalMessage)
                .param("lateCancellation", lateCancellation)
                .param("bookingId", bookingId)
                .param("statutActuel", statutActuel)
                .update();
        return lignesModifiees == 1;
    }

    /** {@code actorId} est {@code null} pour une transition automatique (expiration, #36). */
    void insertHistoryEntry(long bookingId, Long actorId, String previousStatus, String newStatus) {
        jdbc.sql("""
                INSERT INTO booking_status_history (booking_id, actor_id, previous_status, new_status)
                VALUES (:bookingId, :actorId, :previousStatus, :newStatus)
                """)
                .param("bookingId", bookingId)
                .param("actorId", actorId)
                .param("previousStatus", previousStatus)
                .param("newStatus", newStatus)
                .update();
    }

    /** Instant du passage à Terminée (#37), pour {@code BookingView.completedAt} ; vide sinon. */
    Optional<Instant> findCompletedAt(long bookingId) {
        return jdbc.sql("""
                SELECT changed_at FROM booking_status_history
                WHERE booking_id = :bookingId AND new_status = 'TERMINEE'
                """)
                .param("bookingId", bookingId)
                .query((rs, rowNum) -> toInstant(rs.getTimestamp("changed_at")))
                .optional();
    }

    /** Historique du plus ancien au plus récent (ordre chronologique stable). */
    List<BookingStatusChange> findHistory(long bookingId) {
        return jdbc.sql("""
                SELECT actor_id, previous_status, new_status, changed_at
                FROM booking_status_history
                WHERE booking_id = :bookingId
                ORDER BY changed_at, id
                """)
                .param("bookingId", bookingId)
                .query(BookingRepository::mapStatusChange)
                .list();
    }

    private static Booking mapBooking(ResultSet rs, int rowNum) throws SQLException {
        return new Booking(
                rs.getLong("id"),
                rs.getLong("client_id"),
                rs.getLong("creator_id"),
                // offering_id/slot_id sont nullables (ON DELETE SET NULL, #133) : getLong renverrait 0
                // au lieu de null pour une réservation passée dont la prestation ou le créneau a été
                // supprimé depuis.
                rs.getObject("offering_id", Long.class),
                rs.getObject("slot_id", Long.class),
                rs.getBigDecimal("total_price"),
                rs.getString("status"),
                toInstant(rs.getTimestamp("created_at")),
                rs.getString("refusal_message"),
                rs.getBoolean("late_cancellation"),
                rs.getObject("booking_pack_id", Long.class)
        );
    }

    private static BookingStatusChange mapStatusChange(ResultSet rs, int rowNum) throws SQLException {
        return new BookingStatusChange(
                rs.getObject("actor_id", Long.class),
                rs.getString("previous_status"),
                rs.getString("new_status"),
                toInstant(rs.getTimestamp("changed_at"))
        );
    }

    /** Nombre de réservations par statut (#52) ; un pack compte une réservation par créneau. */
    Map<String, Long> countByStatus() {
        Map<String, Long> counts = new HashMap<>();
        jdbc.sql("SELECT status, COUNT(*) AS total FROM bookings GROUP BY status")
                .query((rs, n) -> counts.put(rs.getString("status"), rs.getLong("total")))
                .list();
        return counts;
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
