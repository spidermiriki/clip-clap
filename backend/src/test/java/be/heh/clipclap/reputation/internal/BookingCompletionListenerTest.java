package be.heh.clipclap.reputation.internal;

import be.heh.clipclap.TestcontainersConfiguration;
import be.heh.clipclap.bookings.BookingStatusChanged;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Alimentation des réservations évaluables par l'événement de bookings (#45). Sans
 * {@code @Transactional} : l'écouteur ne s'exécute qu'après le commit de la transaction qui publie
 * l'événement, comme lors d'un vrai passage à Terminée. Les données sont supprimées après chaque test.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class BookingCompletionListenerTest {

    @Autowired ApplicationEventPublisher events;
    @Autowired TransactionTemplate transaction;
    @Autowired JdbcClient jdbc;

    @AfterEach
    void nettoyer() {
        jdbc.sql("DELETE FROM users WHERE email LIKE '%@listener.reviews.test'").update();
    }

    @Test
    void passageATerminee_ouvreLAvisAvecLaDateDeFin() {
        long creator = insertUser("creator@listener.reviews.test", "sub-creator-l1", "CREATOR");
        long client = insertUser("client@listener.reviews.test", "sub-client-l1", "CLIENT");
        long bookingId = insertBooking(creator, client);
        Instant fin = Instant.parse("2027-05-02T18:00:00Z");

        transaction.executeWithoutResult(status -> events.publishEvent(
                new BookingStatusChanged(bookingId, client, creator, "CONFIRMEE", "TERMINEE", creator, fin)));

        var ligne = jdbc.sql("SELECT client_id, creator_id, completed_at FROM reviewable_bookings WHERE booking_id = :b")
                .param("b", bookingId)
                .query((rs, n) -> new Object[] {rs.getLong(1), rs.getLong(2), rs.getTimestamp(3).toInstant()})
                .single();
        assertThat(ligne[0]).isEqualTo(client);
        assertThat(ligne[1]).isEqualTo(creator);
        assertThat(ligne[2]).isEqualTo(fin);
    }

    @Test
    void autreStatut_nOuvrePasDAvis() {
        long creator = insertUser("creator@listener.reviews.test", "sub-creator-l2", "CREATOR");
        long client = insertUser("client@listener.reviews.test", "sub-client-l2", "CLIENT");
        long bookingId = insertBooking(creator, client);

        transaction.executeWithoutResult(status -> events.publishEvent(new BookingStatusChanged(bookingId, client,
                creator, "EN_ATTENTE", "CONFIRMEE", creator, Instant.now().truncatedTo(ChronoUnit.SECONDS))));

        assertThat(compterEvaluables(bookingId)).isZero();
    }

    /** Sans commit (transaction annulée), la prestation n'est pas terminée : pas d'avis. */
    @Test
    void transactionAnnulee_nOuvrePasDAvis() {
        long creator = insertUser("creator@listener.reviews.test", "sub-creator-l3", "CREATOR");
        long client = insertUser("client@listener.reviews.test", "sub-client-l3", "CLIENT");
        long bookingId = insertBooking(creator, client);

        transaction.executeWithoutResult(status -> {
            events.publishEvent(new BookingStatusChanged(bookingId, client, creator, "CONFIRMEE", "TERMINEE",
                    creator, Instant.now()));
            status.setRollbackOnly();
        });

        assertThat(compterEvaluables(bookingId)).isZero();
    }

    /** Un même passage à Terminée reçu deux fois ne crée qu'une ligne. */
    @Test
    void evenementRecuDeuxFois_uneSeuleLigne() {
        long creator = insertUser("creator@listener.reviews.test", "sub-creator-l4", "CREATOR");
        long client = insertUser("client@listener.reviews.test", "sub-client-l4", "CLIENT");
        long bookingId = insertBooking(creator, client);
        var evenement = new BookingStatusChanged(bookingId, client, creator, "CONFIRMEE", "TERMINEE", creator,
                Instant.parse("2027-05-02T18:00:00Z"));

        transaction.executeWithoutResult(status -> events.publishEvent(evenement));
        transaction.executeWithoutResult(status -> events.publishEvent(evenement));

        assertThat(compterEvaluables(bookingId)).isEqualTo(1);
    }

    private long compterEvaluables(long bookingId) {
        return jdbc.sql("SELECT COUNT(*) FROM reviewable_bookings WHERE booking_id = :b")
                .param("b", bookingId).query(Long.class).single();
    }

    private long insertBooking(long creatorId, long clientId) {
        return jdbc.sql("""
                INSERT INTO bookings (client_id, creator_id, total_price, status)
                VALUES (:client, :creator, :p, 'TERMINEE') RETURNING id
                """)
                .param("client", clientId).param("creator", creatorId).param("p", new BigDecimal("100.00"))
                .query(Long.class).single();
    }

    private long insertUser(String email, String sub, String role) {
        return jdbc.sql("INSERT INTO users (email, sub, role) VALUES (:email, :sub, :role) RETURNING id")
                .param("email", email).param("sub", sub).param("role", role)
                .query(Long.class).single();
    }
}
