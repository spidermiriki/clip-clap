package be.heh.clipclap.reputation.internal;

import be.heh.clipclap.TestcontainersConfiguration;
import be.heh.clipclap.reputation.Badge;
import be.heh.clipclap.reputation.BadgeApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/** Badges automatiques (#51, scénarios 36 à 38), autour de chaque seuil. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class BadgeServiceTest {

    @Autowired BadgeApi badgeApi;
    @Autowired JdbcClient jdbc;

    long createur;
    long client;
    int sequence;

    @BeforeEach
    void setUp() {
        createur = insertUser("createur@badges.test", "CREATOR");
        jdbc.sql("INSERT INTO creator_profiles (user_id, display_name, validation_status) VALUES (:id, 'Badges', 'VALIDATED')")
                .param("id", createur).update();
        client = insertUser("client@badges.test", "CLIENT");
    }

    // ── Nouveau (scénario 38) ───────────────────────────────────────────────

    @Test
    void sansPrestationTerminee_estNouveau() {
        assertThat(badgeApi.findBadges(createur)).containsExactly(Badge.NOUVEAU);
    }

    @Test
    void deuxPrestationsTerminees_resteNouveau() {
        terminees(2);

        assertThat(badgeApi.findBadges(createur)).containsExactly(Badge.NOUVEAU);
    }

    @Test
    void troisPrestationsTerminees_nEstPlusNouveau() {
        terminees(3);

        assertThat(badgeApi.findBadges(createur)).isEmpty();
    }

    @Test
    void lesPrestationsDUnAutreCreateur_neComptentPas() {
        long autre = insertUser("autre@badges.test", "CREATOR");
        for (int i = 0; i < 3; i++) {
            terminee(autre);
        }

        assertThat(badgeApi.findBadges(createur)).containsExactly(Badge.NOUVEAU);
    }

    // ── Top créateur (scénario 36) ──────────────────────────────────────────

    @Test
    void dixAvisMoyenneQuatreEtDemi_estTopCreateur() {
        // 5 × 5 + 5 × 4 = 45 / 10 = 4,5 exactement
        avis(5, 5);
        avis(5, 4);

        assertThat(badgeApi.findBadges(createur)).containsExactly(Badge.TOP_CREATEUR);
    }

    @Test
    void dixAvisMoyenneQuatreQuatre_nEstPasTopCreateur() {
        // 4 × 5 + 6 × 4 = 44 / 10 = 4,4
        avis(4, 5);
        avis(6, 4);

        assertThat(badgeApi.findBadges(createur)).isEmpty();
    }

    @Test
    void neufAvisParfaits_nEstPasTopCreateur() {
        avis(9, 5);

        assertThat(badgeApi.findBadges(createur)).isEmpty();
    }

    @Test
    void moyenneJusteSousLeSeuil_nEstPasArrondie() {
        // 8 × 5 + 3 × 3 = 49 / 11 ≈ 4,45 : arrondie à 4,5 à l'affichage, mais sous le seuil
        avis(8, 5);
        avis(3, 3);

        assertThat(badgeApi.findBadges(createur)).isEmpty();
    }

    // ── Réponse rapide (scénario 37) ────────────────────────────────────────

    @Test
    void delaiMoyenSousVingtQuatreHeures_estReponseRapide() {
        // (2 h + 40 h + 20 h) / 3 ≈ 20,7 h : une réponse lente n'empêche pas le badge
        reponse(Duration.ofHours(2));
        reponse(Duration.ofHours(40));
        reponse(Duration.ofHours(20));

        assertThat(badgeApi.findBadges(createur)).containsExactly(Badge.NOUVEAU, Badge.REPONSE_RAPIDE);
    }

    @Test
    void delaiMoyenDeVingtQuatreHeures_nEstPasReponseRapide() {
        reponse(Duration.ofHours(23));
        reponse(Duration.ofHours(25));

        assertThat(badgeApi.findBadges(createur)).containsExactly(Badge.NOUVEAU);
    }

    @Test
    void demandesSansReponse_neComptentPas() {
        reponse(Duration.ofHours(1));
        demandeSansReponse();
        demandeSansReponse();

        assertThat(badgeApi.findBadges(createur)).containsExactly(Badge.NOUVEAU, Badge.REPONSE_RAPIDE);
    }

    @Test
    void aucuneDemandeTraitee_pasDeReponseRapide() {
        demandeSansReponse();

        assertThat(badgeApi.findBadges(createur)).containsExactly(Badge.NOUVEAU);
    }

    @Test
    void topCreateurEtReponseRapide_dansLOrdreDeLEnum() {
        // 10 prestations terminées : plus « Nouveau », il reste les deux autres badges, dans cet ordre
        avis(10, 5);
        reponse(Duration.ofHours(3));

        assertThat(badgeApi.findBadges(createur)).containsExactly(Badge.TOP_CREATEUR, Badge.REPONSE_RAPIDE);
    }

    // ── Outils ──────────────────────────────────────────────────────────────

    private void reponse(Duration delai) {
        Instant demande = Instant.parse("2027-01-10T08:00:00Z");
        long booking = reservation("CONFIRMEE");
        jdbc.sql("""
                INSERT INTO booking_responses (booking_id, creator_id, requested_at, responded_at)
                VALUES (:b, :creator, :requested, :responded)
                """)
                .param("b", booking).param("creator", createur)
                .param("requested", Timestamp.from(demande)).param("responded", Timestamp.from(demande.plus(delai)))
                .update();
    }

    private void demandeSansReponse() {
        long booking = reservation("EN_ATTENTE");
        jdbc.sql("INSERT INTO booking_responses (booking_id, creator_id, requested_at) VALUES (:b, :creator, :requested)")
                .param("b", booking).param("creator", createur)
                .param("requested", Timestamp.from(Instant.parse("2027-01-10T08:00:00Z")))
                .update();
    }

    private long reservation(String statut) {
        return jdbc.sql("INSERT INTO bookings (client_id, creator_id, status) VALUES (:client, :creator, :status) RETURNING id")
                .param("client", client).param("creator", createur).param("status", statut)
                .query(Long.class).single();
    }

    /** Chaque avis porte sur sa propre prestation terminée (un avis par réservation). */
    private void avis(int nombre, int note) {
        for (int i = 0; i < nombre; i++) {
            long booking = terminee(createur);
            jdbc.sql("INSERT INTO reviews (booking_id, rating, comment) VALUES (:b, :r, 'Avis de test')")
                    .param("b", booking).param("r", note).update();
        }
    }

    private void terminees(int nombre) {
        for (int i = 0; i < nombre; i++) {
            terminee(createur);
        }
    }

    private long terminee(long creatorId) {
        long booking = jdbc.sql("""
                INSERT INTO bookings (client_id, creator_id, status) VALUES (:client, :creator, 'TERMINEE') RETURNING id
                """)
                .param("client", client).param("creator", creatorId).query(Long.class).single();
        jdbc.sql("""
                INSERT INTO reviewable_bookings (booking_id, client_id, creator_id, completed_at)
                VALUES (:b, :client, :creator, :at)
                """)
                .param("b", booking).param("client", client).param("creator", creatorId)
                .param("at", Timestamp.from(Instant.now())).update();
        return booking;
    }

    private long insertUser(String email, String role) {
        sequence++;
        return jdbc.sql("INSERT INTO users (email, sub, role) VALUES (:email, :sub, :role) RETURNING id")
                .param("email", email).param("sub", "sub-badges-" + sequence + "-" + email).param("role", role)
                .query(Long.class).single();
    }
}
