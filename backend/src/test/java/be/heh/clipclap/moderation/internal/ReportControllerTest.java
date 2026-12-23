package be.heh.clipclap.moderation.internal;

import be.heh.clipclap.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

/** Signaler un média ou un avis (#46, scénario 32) et les contenus signalés du back-office. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class ReportControllerTest {

    static final String CLIENT = "sub-client@reports.test";
    static final String AUTRE = "sub-autre@reports.test";

    @Autowired WebApplicationContext context;
    @Autowired JdbcClient jdbc;
    @Autowired ReportService service;
    RestTestClient client;

    @BeforeEach
    void setUp() {
        client = RestTestClient.bindToApplicationContext(context)
                .configureServer(mockMvc -> mockMvc.apply(springSecurity()))
                .build();
    }

    // ── Signaler un média ──────────────────────────────────────────────────

    @Test
    @WithMockUser(username = CLIENT)
    void signalerUnMedia_estEnregistre() {
        insertUser("client@reports.test", CLIENT, "CLIENT");
        long media = insertMedia("sub-creator-m1", "https://res.cloudinary.com/demo/photo1.jpg", "PHOTO");

        client.post().uri("/api/reports")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"targetType\":\"MEDIA\",\"targetId\":" + media + ",\"reason\":\"  Image choquante  \"}")
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.id").isNumber()
                .jsonPath("$.targetType").isEqualTo("MEDIA")
                .jsonPath("$.targetId").isEqualTo(media)
                .jsonPath("$.reason").isEqualTo("Image choquante");
    }

    @Test
    @WithMockUser(username = CLIENT)
    void signalerSansMotif_estAccepte() {
        insertUser("client@reports.test", CLIENT, "CLIENT");
        long media = insertMedia("sub-creator-m2", "https://res.cloudinary.com/demo/photo2.jpg", "PHOTO");

        client.post().uri("/api/reports")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"targetType\":\"MEDIA\",\"targetId\":" + media + "}")
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.reason").doesNotExist();
    }

    @Test
    @WithMockUser(username = CLIENT)
    void signalerDeuxFoisLeMemeContenu_repond409() {
        long clientId = insertUser("client@reports.test", CLIENT, "CLIENT");
        long media = insertMedia("sub-creator-m3", "https://res.cloudinary.com/demo/photo3.jpg", "PHOTO");
        service.signaler(clientId, new ReportCommand("MEDIA", media, null));

        client.post().uri("/api/reports")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"targetType\":\"MEDIA\",\"targetId\":" + media + ",\"reason\":\"Encore\"}")
                .exchange()
                .expectStatus().isEqualTo(409);
    }

    @Test
    @WithMockUser(username = AUTRE)
    void unAutreUtilisateur_peutSignalerLeMemeContenu() {
        long clientId = insertUser("client@reports.test", CLIENT, "CLIENT");
        insertUser("autre@reports.test", AUTRE, "CLIENT");
        long media = insertMedia("sub-creator-m4", "https://res.cloudinary.com/demo/photo4.jpg", "PHOTO");
        service.signaler(clientId, new ReportCommand("MEDIA", media, null));

        client.post().uri("/api/reports")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"targetType\":\"MEDIA\",\"targetId\":" + media + "}")
                .exchange()
                .expectStatus().isCreated();
    }

    // ── Signaler un avis (scénario 32) ──────────────────────────────────────

    @Test
    @WithMockUser(username = CLIENT)
    void signalerUnAvis_estEnregistre() {
        insertUser("client@reports.test", CLIENT, "CLIENT");
        long avis = insertReview("sub-creator-r1", "sub-auteur-r1", "Arnaque, ne réservez pas");

        client.post().uri("/api/reports")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"targetType\":\"REVIEW\",\"targetId\":" + avis + ",\"reason\":\"Propos diffamatoires\"}")
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.targetType").isEqualTo("REVIEW")
                .jsonPath("$.targetId").isEqualTo(avis)
                .jsonPath("$.reason").isEqualTo("Propos diffamatoires");
    }

    @Test
    @WithMockUser(username = CLIENT)
    void signalerUnAvisInconnu_repond404() {
        insertUser("client@reports.test", CLIENT, "CLIENT");

        client.post().uri("/api/reports")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"targetType\":\"REVIEW\",\"targetId\":999999}")
                .exchange()
                .expectStatus().isNotFound();
    }

    @Test
    @WithMockUser(username = CLIENT)
    void signalerUnContenuInconnu_repond404() {
        insertUser("client@reports.test", CLIENT, "CLIENT");

        client.post().uri("/api/reports")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"targetType\":\"MEDIA\",\"targetId\":999999}")
                .exchange()
                .expectStatus().isNotFound();
    }

    @Test
    @WithMockUser(username = CLIENT)
    void signalementInvalide_repond400() {
        insertUser("client@reports.test", CLIENT, "CLIENT");
        long media = insertMedia("sub-creator-m5", "https://res.cloudinary.com/demo/photo5.jpg", "PHOTO");

        for (String body : new String[] {
                "{\"targetType\":\"ALBUM\",\"targetId\":" + media + "}",
                "{\"targetId\":" + media + "}",
                "{\"targetType\":\"MEDIA\"}",
                "{\"targetType\":\"MEDIA\",\"targetId\":" + media + ",\"reason\":\"" + "x".repeat(501) + "\"}"}) {
            client.post().uri("/api/reports")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .exchange()
                    .expectStatus().isBadRequest();
        }
    }

    @Test
    void signalerSansEtreConnecte_repond401() {
        client.post().uri("/api/reports")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"targetType\":\"MEDIA\",\"targetId\":1}")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    // ── Scénario 32 : visible dans le back-office ───────────────────────────

    @Test
    @WithMockUser(roles = "ADMIN")
    void backOffice_regroupeLesSignalementsParContenuSansLIdentiteDesAuteurs() {
        long c1 = insertUser("c1@reports.test", "sub-c1-bo", "CLIENT");
        long c2 = insertUser("c2@reports.test", "sub-c2-bo", "CLIENT");
        long photo = insertMedia("sub-creator-bo1", "https://res.cloudinary.com/demo/bo-photo.jpg", "PHOTO");
        long video = insertMedia("sub-creator-bo2", "https://res.cloudinary.com/demo/bo-video.mp4", "VIDEO");
        service.signaler(c1, new ReportCommand("MEDIA", photo, "Spam"));
        service.signaler(c2, new ReportCommand("MEDIA", photo, null));
        service.signaler(c1, new ReportCommand("MEDIA", video, "Contenu offensant"));

        client.get().uri("/api/admin/reports")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.length()").isEqualTo(2)
                .jsonPath("$[?(@.targetId == " + photo + ")].reportCount").isEqualTo(2)
                .jsonPath("$[?(@.targetId == " + photo + ")].preview").isEqualTo("https://res.cloudinary.com/demo/bo-photo.jpg")
                .jsonPath("$[?(@.targetId == " + photo + ")].mediaType").isEqualTo("PHOTO")
                .jsonPath("$[?(@.targetId == " + photo + ")].reasons[0]").isEqualTo("Spam")
                .jsonPath("$[?(@.targetId == " + video + ")].reportCount").isEqualTo(1)
                .jsonPath("$[?(@.targetId == " + video + ")].mediaType").isEqualTo("VIDEO")
                .jsonPath("$[0].reporterId").doesNotExist();

        assertThat(service.findReportedContents())
                .allSatisfy(contenu -> assertThat(contenu.lastReportedAt()).isNotNull());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void backOffice_afficheLeTexteDUnAvisSignale() {
        long c1 = insertUser("c1@reports.test", "sub-c1-avis", "CLIENT");
        long avis = insertReview("sub-creator-bo3", "sub-auteur-bo3", "Photographe désagréable");
        service.signaler(c1, new ReportCommand("REVIEW", avis, "Faux avis"));

        client.get().uri("/api/admin/reports")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.length()").isEqualTo(1)
                .jsonPath("$[0].targetType").isEqualTo("REVIEW")
                .jsonPath("$[0].targetId").isEqualTo(avis)
                .jsonPath("$[0].preview").isEqualTo("Photographe désagréable")
                .jsonPath("$[0].mediaType").doesNotExist()
                .jsonPath("$[0].reasons[0]").isEqualTo("Faux avis");
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void backOffice_contenuSupprimeDepuis_apercuNul() {
        long c1 = insertUser("c1@reports.test", "sub-c1-sup", "CLIENT");
        long media = insertMedia("sub-creator-sup", "https://res.cloudinary.com/demo/sup.jpg", "PHOTO");
        service.signaler(c1, new ReportCommand("MEDIA", media, "Spam"));
        jdbc.sql("DELETE FROM media WHERE id = :id").param("id", media).update();

        client.get().uri("/api/admin/reports")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$[0].targetId").isEqualTo(media)
                .jsonPath("$[0].preview").doesNotExist()
                .jsonPath("$[0].reportCount").isEqualTo(1);
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void backOffice_refuseAUnNonAdministrateur() {
        client.get().uri("/api/admin/reports")
                .exchange()
                .expectStatus().isForbidden();
    }

    // ── Données de test ─────────────────────────────────────────────────────

    private long insertMedia(String creatorSub, String url, String mediaType) {
        long creator = insertUser(creatorSub.replace("sub-", "") + "@reports.test", creatorSub, "CREATOR");
        jdbc.sql("INSERT INTO creator_profiles (user_id, display_name, validation_status) VALUES (:id, 'Créateur', 'VALIDATED')")
                .param("id", creator)
                .update();
        long album = jdbc.sql("INSERT INTO albums (creator_id, name) VALUES (:c, 'Album') RETURNING id")
                .param("c", creator)
                .query(Long.class).single();
        return jdbc.sql("""
                INSERT INTO media (album_id, url, cloudinary_public_id, media_type)
                VALUES (:a, :url, 'clicclap/test', :type) RETURNING id
                """)
                .param("a", album).param("url", url).param("type", mediaType)
                .query(Long.class).single();
    }

    /** Un avis publié sur une prestation terminée, inséré directement (données de test). */
    private long insertReview(String creatorSub, String auteurSub, String texte) {
        long creator = insertUser(creatorSub.replace("sub-", "") + "@reports.test", creatorSub, "CREATOR");
        long auteur = insertUser(auteurSub.replace("sub-", "") + "@reports.test", auteurSub, "CLIENT");
        long booking = jdbc.sql("""
                INSERT INTO bookings (client_id, creator_id, total_price, status)
                VALUES (:client, :creator, 100.00, 'TERMINEE') RETURNING id
                """)
                .param("client", auteur).param("creator", creator)
                .query(Long.class).single();
        jdbc.sql("""
                INSERT INTO reviewable_bookings (booking_id, client_id, creator_id, completed_at)
                VALUES (:b, :client, :creator, now())
                """)
                .param("b", booking).param("client", auteur).param("creator", creator)
                .update();
        return jdbc.sql("INSERT INTO reviews (booking_id, rating, comment) VALUES (:b, 2, :t) RETURNING id")
                .param("b", booking).param("t", texte)
                .query(Long.class).single();
    }

    private long insertUser(String email, String sub, String role) {
        return jdbc.sql("INSERT INTO users (email, sub, role) VALUES (:email, :sub, :role) RETURNING id")
                .param("email", email).param("sub", sub).param("role", role)
                .query(Long.class).single();
    }
}
