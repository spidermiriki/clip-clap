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
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Délai de réponse des créateurs (#163), alimenté par l'événement de bookings. Sans
 * {@code @Transactional}, comme {@link BookingCompletionListenerTest} : l'écouteur ne s'exécute
 * qu'après le commit. Les données sont supprimées après chaque test.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class BookingResponseListenerTest {

    static final Instant DEMANDE = Instant.parse("2027-05-02T08:00:00Z");

    @Autowired ApplicationEventPublisher events;
    @Autowired TransactionTemplate transaction;
    @Autowired JdbcClient jdbc;

    @AfterEach
    void nettoyer() {
        jdbc.sql("DELETE FROM users WHERE email LIKE '%@listener.responses.test'").update();
    }

    @Test
    void demandePuisConfirmation_noteLeDelaiDeReponse() {
        long[] r = reservation("r1");

        publier(r, null, "EN_ATTENTE", r[1], DEMANDE);
        publier(r, "EN_ATTENTE", "CONFIRMEE", r[2], DEMANDE.plusSeconds(3 * 3600));

        assertThat(reponse(r[0])).containsExactly(DEMANDE, DEMANDE.plusSeconds(3 * 3600));
    }

    @Test
    void refus_estUneReponse() {
        long[] r = reservation("r2");

        publier(r, null, "EN_ATTENTE", r[1], DEMANDE);
        publier(r, "EN_ATTENTE", "REFUSEE", r[2], DEMANDE.plusSeconds(1800));

        assertThat(reponse(r[0]).get(1)).isEqualTo(DEMANDE.plusSeconds(1800));
    }

    @Test
    void expirationOuAnnulation_nEstPasUneReponse() {
        long[] expiree = reservation("r3");
        long[] annulee = reservation("r4");

        publier(expiree, null, "EN_ATTENTE", expiree[1], DEMANDE);
        publier(expiree, "EN_ATTENTE", "EXPIREE", null, DEMANDE.plusSeconds(48 * 3600));
        publier(annulee, null, "EN_ATTENTE", annulee[1], DEMANDE);
        publier(annulee, "EN_ATTENTE", "ANNULEE", annulee[1], DEMANDE.plusSeconds(600));

        assertThat(reponse(expiree[0]).get(1)).isNull();
        assertThat(reponse(annulee[0]).get(1)).isNull();
    }

    @Test
    void reponseSansDemandeConnue_nEstPasComptee() {
        long[] r = reservation("r5");

        publier(r, "EN_ATTENTE", "CONFIRMEE", r[2], DEMANDE);

        assertThat(jdbc.sql("SELECT COUNT(*) FROM booking_responses WHERE booking_id = :b")
                .param("b", r[0]).query(Long.class).single()).isZero();
    }

    @Test
    void creationRecueDeuxFois_uneSeuleLigneAvecLaPremiereDate() {
        long[] r = reservation("r6");

        publier(r, null, "EN_ATTENTE", r[1], DEMANDE);
        publier(r, null, "EN_ATTENTE", r[1], DEMANDE.plusSeconds(60));

        assertThat(reponse(r[0])).containsExactly(DEMANDE, null);
    }

    /** Transaction annulée : la demande n'a jamais existé. */
    @Test
    void transactionAnnulee_rienNEstNote() {
        long[] r = reservation("r7");

        transaction.executeWithoutResult(status -> {
            events.publishEvent(new BookingStatusChanged(r[0], r[1], r[2], null, "EN_ATTENTE", r[1], DEMANDE));
            status.setRollbackOnly();
        });

        assertThat(jdbc.sql("SELECT COUNT(*) FROM booking_responses WHERE booking_id = :b")
                .param("b", r[0]).query(Long.class).single()).isZero();
    }

    private void publier(long[] r, String avant, String apres, Long acteur, Instant quand) {
        transaction.executeWithoutResult(status -> events.publishEvent(
                new BookingStatusChanged(r[0], r[1], r[2], avant, apres, acteur, quand)));
    }

    /** [requested_at, responded_at] de la réservation. */
    private List<Instant> reponse(long bookingId) {
        return jdbc.sql("SELECT requested_at, responded_at FROM booking_responses WHERE booking_id = :b")
                .param("b", bookingId)
                .query((rs, n) -> java.util.Arrays.asList(
                        rs.getTimestamp(1).toInstant(),
                        rs.getTimestamp(2) == null ? null : rs.getTimestamp(2).toInstant()))
                .single();
    }

    /** [bookingId, clientId, creatorId] d'une réservation en attente. */
    private long[] reservation(String suffixe) {
        long creator = insertUser("creator-" + suffixe + "@listener.responses.test", "sub-creator-" + suffixe, "CREATOR");
        long client = insertUser("client-" + suffixe + "@listener.responses.test", "sub-client-" + suffixe, "CLIENT");
        long booking = jdbc.sql("""
                INSERT INTO bookings (client_id, creator_id, total_price, status)
                VALUES (:client, :creator, :p, 'EN_ATTENTE') RETURNING id
                """)
                .param("client", client).param("creator", creator).param("p", new BigDecimal("100.00"))
                .query(Long.class).single();
        return new long[] {booking, client, creator};
    }

    private long insertUser(String email, String sub, String role) {
        return jdbc.sql("INSERT INTO users (email, sub, role) VALUES (:email, :sub, :role) RETURNING id")
                .param("email", email).param("sub", sub).param("role", role)
                .query(Long.class).single();
    }
}
