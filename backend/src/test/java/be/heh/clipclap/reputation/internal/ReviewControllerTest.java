package be.heh.clipclap.reputation.internal;

import be.heh.clipclap.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

/**
 * Avis et notes (#45, scénarios 28 à 31). Horloge figée (même technique que {@code bookingsClock})
 * pour tester la frontière des 30 jours. Les réservations évaluables sont posées directement :
 * leur alimentation par l'événement de bookings est couverte par {@link BookingCompletionListenerTest}.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class ReviewControllerTest {

    static final Instant MAINTENANT = Instant.parse("2027-03-15T10:00:00Z");
    static final String CLIENT = "sub-client@reviews.test";
    static final String AUTRE_CLIENT = "sub-autre@reviews.test";

    @TestBean(name = "reputationClock") Clock reputationClock;
    @Autowired WebApplicationContext context;
    @Autowired JdbcClient jdbc;
    @Autowired ReviewService service;
    RestTestClient client;

    static Clock reputationClock() {
        return Clock.fixed(MAINTENANT, ZoneOffset.UTC);
    }

    @BeforeEach
    void setUp() {
        client = RestTestClient.bindToApplicationContext(context)
                .configureServer(mockMvc -> mockMvc.apply(springSecurity()))
                .build();
    }

    // ── Scénario 28 : avis après une prestation terminée, visible sur le profil public ──

    @Test
    @WithMockUser(username = CLIENT)
    void laisserUnAvis_apresUnePrestationTerminee_estVisibleSurLeProfilPublic() {
        long creator = insertCreator("creator@reviews.test", "sub-creator-r1");
        long clientId = insertUser("client@reviews.test", CLIENT, "CLIENT");
        long bookingId = insertTerminee(creator, clientId, MAINTENANT.minus(Duration.ofDays(2)));

        client.post().uri("/api/reviews")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"bookingId\":" + bookingId + ",\"rating\":4,\"comment\":\"  Très belles photos  \"}")
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.id").isNumber()
                .jsonPath("$.bookingId").isEqualTo(bookingId)
                .jsonPath("$.creatorId").isEqualTo(creator)
                .jsonPath("$.rating").isEqualTo(4)
                .jsonPath("$.comment").isEqualTo("Très belles photos");

        client.get().uri("/api/catalog/creators/{id}", creator)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.reviews.count").isEqualTo(1)
                .jsonPath("$.reviews.averageRating").isEqualTo(4.0)
                .jsonPath("$.reviews.reviews[0].rating").isEqualTo(4)
                .jsonPath("$.reviews.reviews[0].comment").isEqualTo("Très belles photos")
                .jsonPath("$.reviews.reviews[0].clientId").doesNotExist()
                .jsonPath("$.reviews.reviews[0].bookingId").doesNotExist();
    }

    @Test
    void profilPublic_sansAvis_moyenneNulleEtListeVide() {
        long creator = insertCreator("creator@reviews.test", "sub-creator-r2");

        client.get().uri("/api/catalog/creators/{id}", creator)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.reviews.count").isEqualTo(0)
                .jsonPath("$.reviews.averageRating").doesNotExist()
                .jsonPath("$.reviews.reviews.length()").isEqualTo(0);
    }

    @Test
    void profilPublic_noteMoyenneDePlusieursAvis() {
        long creator = insertCreator("creator@reviews.test", "sub-creator-r3");
        long client1 = insertUser("c1@reviews.test", "sub-c1-r3", "CLIENT");
        long client2 = insertUser("c2@reviews.test", "sub-c2-r3", "CLIENT");
        long b1 = insertTerminee(creator, client1, MAINTENANT.minus(Duration.ofDays(1)));
        long b2 = insertTerminee(creator, client2, MAINTENANT.minus(Duration.ofDays(1)));
        service.creer(client1, new ReviewCommand(b1, 5, "Parfait"));
        service.creer(client2, new ReviewCommand(b2, 2, "Retard"));

        client.get().uri("/api/catalog/creators/{id}", creator)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.reviews.count").isEqualTo(2)
                .jsonPath("$.reviews.averageRating").isEqualTo(3.5);
    }

    // ── Scénario 29 : pas de prestation terminée ────────────────────────────

    @Test
    @WithMockUser(username = CLIENT)
    void laisserUnAvis_sansPrestationTerminee_repond404() {
        long creator = insertCreator("creator@reviews.test", "sub-creator-r4");
        insertUser("client@reviews.test", CLIENT, "CLIENT");
        long clientId = idOf(CLIENT);
        long bookingConfirmee = insertBooking(creator, clientId, "CONFIRMEE");

        client.post().uri("/api/reviews")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"bookingId\":" + bookingConfirmee + ",\"rating\":5,\"comment\":\"Trop tôt\"}")
                .exchange()
                .expectStatus().isNotFound();
    }

    @Test
    @WithMockUser(username = AUTRE_CLIENT)
    void laisserUnAvis_surLaPrestationDUnAutreClient_repond404() {
        long creator = insertCreator("creator@reviews.test", "sub-creator-r5");
        long clientId = insertUser("client@reviews.test", CLIENT, "CLIENT");
        insertUser("autre@reviews.test", AUTRE_CLIENT, "CLIENT");
        long bookingId = insertTerminee(creator, clientId, MAINTENANT.minus(Duration.ofDays(1)));

        client.post().uri("/api/reviews")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"bookingId\":" + bookingId + ",\"rating\":5,\"comment\":\"Pas le mien\"}")
                .exchange()
                .expectStatus().isNotFound();
    }

    // ── Scénario 30 : un seul avis par prestation terminée ──────────────────

    @Test
    @WithMockUser(username = CLIENT)
    void laisserUnDeuxiemeAvis_surLaMemePrestation_repond409() {
        long creator = insertCreator("creator@reviews.test", "sub-creator-r6");
        long clientId = insertUser("client@reviews.test", CLIENT, "CLIENT");
        long bookingId = insertTerminee(creator, clientId, MAINTENANT.minus(Duration.ofDays(1)));
        service.creer(clientId, new ReviewCommand(bookingId, 5, "Premier avis"));

        client.post().uri("/api/reviews")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"bookingId\":" + bookingId + ",\"rating\":1,\"comment\":\"Second avis\"}")
                .exchange()
                .expectStatus().isEqualTo(409);
    }

    // ── Avis supprimé par la modération (#48) ────────────────────────────────

    @Test
    @WithMockUser(username = CLIENT)
    void avisSupprimeParLaModeration_nouvelAvisRefuse409EtPlusProposeAEvaluer() {
        long creator = insertCreator("creator@reviews.test", "sub-creator-mod1");
        long clientId = insertUser("client@reviews.test", CLIENT, "CLIENT");
        long bookingId = insertTerminee(creator, clientId, MAINTENANT.minus(Duration.ofDays(1)));
        long reviewId = service.creer(clientId, new ReviewCommand(bookingId, 1, "Avis injurieux")).id();

        service.deleteReviewByModeration(reviewId);

        assertThat(service.findCreatorReviews(creator).count()).isZero();
        client.post().uri("/api/reviews")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"bookingId\":" + bookingId + ",\"rating\":3,\"comment\":\"Nouvel essai\"}")
                .exchange()
                .expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.title").isEqualTo("Avis supprimé par la modération");
        client.get().uri("/api/reviews/mine")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.reviews.length()").isEqualTo(0)
                .jsonPath("$.reviewable.length()").isEqualTo(0);
    }

    @Test
    void suppressionParLaModeration_avisInexistant_sansEffet() {
        service.deleteReviewByModeration(999_999L);
    }

    // ── Scénario 31 : délai de 30 jours ─────────────────────────────────────

    @Test
    @WithMockUser(username = CLIENT)
    void laisserUnAvis_plusDe30JoursApresLaFin_repond409() {
        long creator = insertCreator("creator@reviews.test", "sub-creator-r7");
        long clientId = insertUser("client@reviews.test", CLIENT, "CLIENT");
        long bookingId = insertTerminee(creator, clientId, MAINTENANT.minus(Duration.ofDays(30)).minusSeconds(1));

        client.post().uri("/api/reviews")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"bookingId\":" + bookingId + ",\"rating\":5,\"comment\":\"Trop tard\"}")
                .exchange()
                .expectStatus().isEqualTo(409);
    }

    @Test
    @WithMockUser(username = CLIENT)
    void laisserUnAvis_exactement30JoursApresLaFin_estAccepte() {
        long creator = insertCreator("creator@reviews.test", "sub-creator-r8");
        long clientId = insertUser("client@reviews.test", CLIENT, "CLIENT");
        long bookingId = insertTerminee(creator, clientId, MAINTENANT.minus(Duration.ofDays(30)));

        client.post().uri("/api/reviews")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"bookingId\":" + bookingId + ",\"rating\":5,\"comment\":\"Juste à temps\"}")
                .exchange()
                .expectStatus().isCreated();
    }

    // ── Validation ──────────────────────────────────────────────────────────

    @Test
    @WithMockUser(username = CLIENT)
    void laisserUnAvis_noteHorsBornesOuTexteVide_repond400() {
        long creator = insertCreator("creator@reviews.test", "sub-creator-r9");
        long clientId = insertUser("client@reviews.test", CLIENT, "CLIENT");
        long bookingId = insertTerminee(creator, clientId, MAINTENANT.minus(Duration.ofDays(1)));

        for (String body : new String[] {
                "{\"bookingId\":" + bookingId + ",\"rating\":0,\"comment\":\"Note trop basse\"}",
                "{\"bookingId\":" + bookingId + ",\"rating\":6,\"comment\":\"Note trop haute\"}",
                "{\"bookingId\":" + bookingId + ",\"comment\":\"Sans note\"}",
                "{\"bookingId\":" + bookingId + ",\"rating\":3,\"comment\":\"   \"}",
                "{\"bookingId\":" + bookingId + ",\"rating\":3,\"comment\":\"" + "x".repeat(1001) + "\"}",
                "{\"rating\":3,\"comment\":\"Sans réservation\"}"}) {
            client.post().uri("/api/reviews")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .exchange()
                    .expectStatus().isBadRequest();
        }
    }

    @Test
    void laisserUnAvis_sansEtreConnecte_repond401() {
        client.post().uri("/api/reviews")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"bookingId\":1,\"rating\":5,\"comment\":\"Anonyme\"}")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    // ── Modifier et supprimer son propre avis ───────────────────────────────

    @Test
    @WithMockUser(username = CLIENT)
    void modifierSonAvis_memeApresLeDelaiDe30Jours() {
        long creator = insertCreator("creator@reviews.test", "sub-creator-r10");
        long clientId = insertUser("client@reviews.test", CLIENT, "CLIENT");
        long bookingId = insertTerminee(creator, clientId, MAINTENANT.minus(Duration.ofDays(10)));
        long reviewId = service.creer(clientId, new ReviewCommand(bookingId, 3, "Correct")).id();
        jdbc.sql("UPDATE reviewable_bookings SET completed_at = :t WHERE booking_id = :b")
                .param("t", OffsetDateTime.ofInstant(MAINTENANT.minus(Duration.ofDays(60)), ZoneOffset.UTC))
                .param("b", bookingId)
                .update();

        client.put().uri("/api/reviews/{id}", reviewId)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"rating\":5,\"comment\":\"Finalement excellent\"}")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.rating").isEqualTo(5)
                .jsonPath("$.comment").isEqualTo("Finalement excellent")
                .jsonPath("$.updatedAt").isNotEmpty();
    }

    @Test
    @WithMockUser(username = CLIENT)
    void supprimerSonAvis_leRetireDuProfilPublic() {
        long creator = insertCreator("creator@reviews.test", "sub-creator-r11");
        long clientId = insertUser("client@reviews.test", CLIENT, "CLIENT");
        long bookingId = insertTerminee(creator, clientId, MAINTENANT.minus(Duration.ofDays(1)));
        long reviewId = service.creer(clientId, new ReviewCommand(bookingId, 1, "Décevant")).id();

        client.delete().uri("/api/reviews/{id}", reviewId)
                .exchange()
                .expectStatus().isNoContent();

        client.get().uri("/api/catalog/creators/{id}", creator)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.reviews.count").isEqualTo(0);
    }

    @Test
    @WithMockUser(username = AUTRE_CLIENT)
    void modifierOuSupprimerLAvisDUnAutreClient_repond404() {
        long creator = insertCreator("creator@reviews.test", "sub-creator-r12");
        long clientId = insertUser("client@reviews.test", CLIENT, "CLIENT");
        insertUser("autre@reviews.test", AUTRE_CLIENT, "CLIENT");
        long bookingId = insertTerminee(creator, clientId, MAINTENANT.minus(Duration.ofDays(1)));
        long reviewId = service.creer(clientId, new ReviewCommand(bookingId, 4, "Le mien")).id();

        client.put().uri("/api/reviews/{id}", reviewId)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"rating\":1,\"comment\":\"Pas le tien\"}")
                .exchange()
                .expectStatus().isNotFound();
        client.delete().uri("/api/reviews/{id}", reviewId)
                .exchange()
                .expectStatus().isNotFound();

        assertThat(service.findCreatorReviews(creator).reviews())
                .singleElement()
                .satisfies(r -> assertThat(r.comment()).isEqualTo("Le mien"));
    }

    // ── Mes avis ────────────────────────────────────────────────────────────

    @Test
    @WithMockUser(username = CLIENT)
    void mesAvis_listeSesAvisEtLesPrestationsEncoreEvaluables() {
        long creator = insertCreator("creator@reviews.test", "sub-creator-r13");
        long clientId = insertUser("client@reviews.test", CLIENT, "CLIENT");
        long dejaEvaluee = insertTerminee(creator, clientId, MAINTENANT.minus(Duration.ofDays(3)));
        long aEvaluer = insertTerminee(creator, clientId, MAINTENANT.minus(Duration.ofDays(5)));
        insertTerminee(creator, clientId, MAINTENANT.minus(Duration.ofDays(31)));
        service.creer(clientId, new ReviewCommand(dejaEvaluee, 5, "Super"));

        client.get().uri("/api/reviews/mine")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.reviews.length()").isEqualTo(1)
                .jsonPath("$.reviews[0].bookingId").isEqualTo(dejaEvaluee)
                .jsonPath("$.reviewable.length()").isEqualTo(1)
                .jsonPath("$.reviewable[0].bookingId").isEqualTo(aEvaluer)
                .jsonPath("$.reviewable[0].reviewDeadline").isEqualTo("2027-04-09T10:00:00Z");
    }

    // ── Données de test ─────────────────────────────────────────────────────

    /** Réservation terminée et évaluable, comme après le passage de l'événement de bookings. */
    private long insertTerminee(long creatorId, long clientId, Instant completedAt) {
        long bookingId = insertBooking(creatorId, clientId, "TERMINEE");
        service.ouvrirAvis(bookingId, clientId, creatorId, completedAt);
        return bookingId;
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

    private long idOf(String sub) {
        return jdbc.sql("SELECT id FROM users WHERE sub = :sub").param("sub", sub).query(Long.class).single();
    }

    private long insertUser(String email, String sub, String role) {
        return jdbc.sql("INSERT INTO users (email, sub, role) VALUES (:email, :sub, :role) RETURNING id")
                .param("email", email).param("sub", sub).param("role", role)
                .query(Long.class).single();
    }

    private long insertCreator(String email, String sub) {
        long id = insertUser(email, sub, "CREATOR");
        jdbc.sql("INSERT INTO creator_profiles (user_id, display_name, validation_status) VALUES (:id, :n, 'VALIDATED')")
                .param("id", id).param("n", email)
                .update();
        return id;
    }
}
