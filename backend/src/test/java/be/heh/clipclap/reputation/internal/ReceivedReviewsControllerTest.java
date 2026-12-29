package be.heh.clipclap.reputation.internal;

import be.heh.clipclap.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

/**
 * Avis reçus et délai moyen de réponse sur le tableau de bord créateur (#179). Le délai reprend la
 * requête du badge « Réponse rapide », déjà testée autour de son seuil dans {@link BadgeServiceTest}.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class ReceivedReviewsControllerTest {

    static final String CREATEUR = "sub-createur@received.test";
    static final String CLIENT = "sub-client@received.test";

    @Autowired WebApplicationContext context;
    @Autowired JdbcClient jdbc;
    @Autowired ReviewService service;
    RestTestClient client;

    @BeforeEach
    void setUp() {
        client = RestTestClient.bindToApplicationContext(context)
                .configureServer(mockMvc -> mockMvc.apply(springSecurity()))
                .build();
    }

    @Test
    @WithMockUser(username = CREATEUR, roles = "CREATOR")
    void sansAvisNiReponse_moyenneEtDelaiNulsEtListeVide() {
        // Profil en attente de validation : absent du profil public, mais son tableau de bord répond
        insertCreator("createur@received.test", CREATEUR, "PENDING");

        client.get().uri("/api/reviews/received")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.count").isEqualTo(0)
                .jsonPath("$.averageRating").doesNotExist()
                .jsonPath("$.averageResponseHours").doesNotExist()
                .jsonPath("$.reviews.length()").isEqualTo(0);
    }

    @Test
    @WithMockUser(username = CREATEUR, roles = "CREATOR")
    void avecAvisEtReponses_moyenneDelaiEtAvisDuPlusRecentAuPlusAncien() {
        long createur = insertCreator("createur@received.test", CREATEUR, "VALIDATED");
        long client1 = insertUser("c1@received.test", "sub-c1@received.test", "CLIENT");
        long client2 = insertUser("c2@received.test", "sub-c2@received.test", "CLIENT");
        long ancien = avis(createur, client1, 5, "Parfait", Instant.parse("2027-01-10T10:00:00Z"));
        long recent = avis(createur, client2, 2, "Retard", Instant.parse("2027-02-10T10:00:00Z"));
        reponse(createur, client1, Duration.ofHours(10));
        reponse(createur, client2, Duration.ofHours(20));
        demandeSansReponse(createur, client1);

        client.get().uri("/api/reviews/received")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.count").isEqualTo(2)
                .jsonPath("$.averageRating").isEqualTo(3.5)
                // (10 h + 20 h) / 2 : la demande sans réponse ne compte pas
                .jsonPath("$.averageResponseHours").isEqualTo(15.0)
                .jsonPath("$.reviews[0].id").isEqualTo(recent)
                .jsonPath("$.reviews[0].rating").isEqualTo(2)
                .jsonPath("$.reviews[0].comment").isEqualTo("Retard")
                .jsonPath("$.reviews[1].id").isEqualTo(ancien)
                .jsonPath("$.reviews[0].clientId").doesNotExist()
                .jsonPath("$.reviews[0].bookingId").doesNotExist();
    }

    @Test
    @WithMockUser(username = CREATEUR, roles = "CREATOR")
    void lesAvisEtReponsesDUnAutreCreateur_neComptentPas() {
        insertCreator("createur@received.test", CREATEUR, "VALIDATED");
        long autre = insertCreator("autre@received.test", "sub-autre@received.test", "VALIDATED");
        long clientId = insertUser("c1@received.test", "sub-c1@received.test", "CLIENT");
        avis(autre, clientId, 4, "Bien", Instant.parse("2027-01-10T10:00:00Z"));
        reponse(autre, clientId, Duration.ofHours(3));

        client.get().uri("/api/reviews/received")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.count").isEqualTo(0)
                .jsonPath("$.averageResponseHours").doesNotExist();
    }

    @Test
    @WithMockUser(username = CLIENT, roles = "CLIENT")
    void unClient_repond403() {
        insertUser("client@received.test", CLIENT, "CLIENT");

        client.get().uri("/api/reviews/received")
                .exchange()
                .expectStatus().isForbidden()
                .expectBody()
                .jsonPath("$.title").isEqualTo("Réservé aux créateurs");
    }

    @Test
    void sansToken_repond401() {
        client.get().uri("/api/reviews/received")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    // ── Données de test ─────────────────────────────────────────────────────

    /** Avis sur une prestation terminée hier, daté de {@code creeLe} pour tester l'ordre. */
    private long avis(long createur, long clientId, int note, String texte, Instant creeLe) {
        long booking = insertBooking(createur, clientId, "TERMINEE");
        service.ouvrirAvis(booking, clientId, createur, Instant.now().minus(Duration.ofDays(1)));
        long id = service.creer(clientId, new ReviewCommand(booking, note, texte)).id();
        jdbc.sql("UPDATE reviews SET created_at = :d WHERE id = :id")
                .param("d", Timestamp.from(creeLe)).param("id", id)
                .update();
        return id;
    }

    private void reponse(long createur, long clientId, Duration delai) {
        long booking = insertBooking(createur, clientId, "CONFIRMEE");
        Instant demande = Instant.parse("2027-01-10T08:00:00Z");
        jdbc.sql("""
                INSERT INTO booking_responses (booking_id, creator_id, requested_at, responded_at)
                VALUES (:b, :creator, :requested, :responded)
                """)
                .param("b", booking).param("creator", createur)
                .param("requested", Timestamp.from(demande)).param("responded", Timestamp.from(demande.plus(delai)))
                .update();
    }

    private void demandeSansReponse(long createur, long clientId) {
        long booking = insertBooking(createur, clientId, "EN_ATTENTE");
        jdbc.sql("INSERT INTO booking_responses (booking_id, creator_id, requested_at) VALUES (:b, :creator, :requested)")
                .param("b", booking).param("creator", createur)
                .param("requested", Timestamp.from(Instant.parse("2027-01-10T08:00:00Z")))
                .update();
    }

    private long insertBooking(long creatorId, long clientId, String status) {
        long offering = jdbc.sql("""
                INSERT INTO offerings (creator_id, name, duration_minutes, base_price)
                VALUES (:c, 'Séance', 60, :p) RETURNING id
                """)
                .param("c", creatorId).param("p", new BigDecimal("100.00"))
                .query(Long.class).single();
        return jdbc.sql("""
                INSERT INTO bookings (client_id, creator_id, offering_id, total_price, status)
                VALUES (:client, :creator, :offering, :p, :status) RETURNING id
                """)
                .param("client", clientId).param("creator", creatorId).param("offering", offering)
                .param("p", new BigDecimal("100.00")).param("status", status)
                .query(Long.class).single();
    }

    private long insertUser(String email, String sub, String role) {
        return jdbc.sql("INSERT INTO users (email, sub, role) VALUES (:email, :sub, :role) RETURNING id")
                .param("email", email).param("sub", sub).param("role", role)
                .query(Long.class).single();
    }

    private long insertCreator(String email, String sub, String statut) {
        long id = insertUser(email, sub, "CREATOR");
        jdbc.sql("INSERT INTO creator_profiles (user_id, display_name, validation_status) VALUES (:id, :n, :s)")
                .param("id", id).param("n", email).param("s", statut)
                .update();
        return id;
    }
}
