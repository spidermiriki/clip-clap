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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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

    // ── Traitement par l'administrateur (#48) ───────────────────────────────

    static final String ADMIN = "sub-admin@reports.test";

    @Test
    @WithMockUser(username = ADMIN, roles = "ADMIN")
    void scenario33_supprimerUnMediaSignale_disparaitDuProfilEtSignalementsClotures() {
        long admin = insertUser("admin@reports.test", ADMIN, "ADMIN");
        long c1 = insertUser("c1@reports.test", "sub-c1-t33", "CLIENT");
        long c2 = insertUser("c2@reports.test", "sub-c2-t33", "CLIENT");
        long media = insertMedia("sub-creator-t33", "https://res.cloudinary.com/demo/t33.jpg", "PHOTO");
        long creator = jdbc.sql("SELECT id FROM users WHERE sub = 'sub-creator-t33'").query(Long.class).single();
        service.signaler(c1, new ReportCommand("MEDIA", media, "Choquant"));
        service.signaler(c2, new ReportCommand("MEDIA", media, null));

        client.post().uri("/api/admin/reports/MEDIA/{id}/delete-content", media)
                .exchange()
                .expectStatus().isNoContent();

        assertThat(jdbc.sql("SELECT COUNT(*) FROM media WHERE id = :id").param("id", media).query(Long.class).single())
                .isZero();
        client.get().uri("/api/catalog/creators/{id}", creator)
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.albums[0].photos.length()").isEqualTo(0);
        assertThat(resolutions("MEDIA", media)).containsOnly("CONTENT_DELETED:" + admin);
        client.get().uri("/api/admin/reports")
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.length()").isEqualTo(0);
    }

    @Test
    @WithMockUser(username = ADMIN, roles = "ADMIN")
    void scenario33_supprimerUnAvisSignale_disparaitDuProfilPublic() {
        long admin = insertUser("admin@reports.test", ADMIN, "ADMIN");
        long c1 = insertUser("c1@reports.test", "sub-c1-t33r", "CLIENT");
        long avis = insertReview("sub-creator-t33r", "sub-auteur-t33r", "Propos injurieux");
        long creator = jdbc.sql("SELECT id FROM users WHERE sub = 'sub-creator-t33r'").query(Long.class).single();
        jdbc.sql("INSERT INTO creator_profiles (user_id, display_name, validation_status) VALUES (:id, 'Créateur', 'VALIDATED')")
                .param("id", creator).update();
        service.signaler(c1, new ReportCommand("REVIEW", avis, "Insultes"));

        client.post().uri("/api/admin/reports/REVIEW/{id}/delete-content", avis)
                .exchange()
                .expectStatus().isNoContent();

        client.get().uri("/api/catalog/creators/{id}", creator)
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.reviews.count").isEqualTo(0);
        assertThat(resolutions("REVIEW", avis)).containsOnly("CONTENT_DELETED:" + admin);
    }

    @Test
    @WithMockUser(username = ADMIN, roles = "ADMIN")
    void scenario34_leverLeSignalement_contenuConserveEtSignalementsClotures() {
        long admin = insertUser("admin@reports.test", ADMIN, "ADMIN");
        long c1 = insertUser("c1@reports.test", "sub-c1-t34", "CLIENT");
        long media = insertMedia("sub-creator-t34", "https://res.cloudinary.com/demo/t34.jpg", "PHOTO");
        service.signaler(c1, new ReportCommand("MEDIA", media, "Je n'aime pas"));

        client.post().uri("/api/admin/reports/MEDIA/{id}/dismiss", media)
                .exchange()
                .expectStatus().isNoContent();

        assertThat(jdbc.sql("SELECT COUNT(*) FROM media WHERE id = :id").param("id", media).query(Long.class).single())
                .isEqualTo(1);
        assertThat(resolutions("MEDIA", media)).containsOnly("DISMISSED:" + admin);
        assertThat(service.findReportedContents()).isEmpty();
        // Un signalement levé ne se répète pas pour la même personne (clé unique conservée)
        assertThatThrownBy(() -> service.signaler(c1, new ReportCommand("MEDIA", media, "Encore")))
                .isInstanceOf(AlreadyReportedException.class);
    }

    @Test
    @WithMockUser(username = ADMIN, roles = "ADMIN")
    void traiterUnContenu_neToucheAuxSignalementsDAucunAutreContenu() {
        insertUser("admin@reports.test", ADMIN, "ADMIN");
        long c1 = insertUser("c1@reports.test", "sub-c1-autre", "CLIENT");
        long traite = insertMedia("sub-creator-a1", "https://res.cloudinary.com/demo/a1.jpg", "PHOTO");
        long garde = insertMedia("sub-creator-a2", "https://res.cloudinary.com/demo/a2.jpg", "PHOTO");
        service.signaler(c1, new ReportCommand("MEDIA", traite, null));
        service.signaler(c1, new ReportCommand("MEDIA", garde, null));

        client.post().uri("/api/admin/reports/MEDIA/{id}/dismiss", traite)
                .exchange()
                .expectStatus().isNoContent();

        assertThat(service.findReportedContents()).extracting(c -> c.targetId()).containsExactly(garde);
        assertThat(resolutions("MEDIA", garde)).containsOnly("ouvert");
    }

    @Test
    @WithMockUser(username = ADMIN, roles = "ADMIN")
    void supprimerUnContenuDejaDisparu_clotureQuandMemeLesSignalements() {
        long admin = insertUser("admin@reports.test", ADMIN, "ADMIN");
        long c1 = insertUser("c1@reports.test", "sub-c1-dis", "CLIENT");
        long media = insertMedia("sub-creator-dis", "https://res.cloudinary.com/demo/dis.jpg", "PHOTO");
        service.signaler(c1, new ReportCommand("MEDIA", media, null));
        jdbc.sql("DELETE FROM media WHERE id = :id").param("id", media).update();

        client.post().uri("/api/admin/reports/MEDIA/{id}/delete-content", media)
                .exchange()
                .expectStatus().isNoContent();

        assertThat(resolutions("MEDIA", media)).containsOnly("CONTENT_DELETED:" + admin);
    }

    @Test
    @WithMockUser(username = ADMIN, roles = "ADMIN")
    void sansSignalementOuvert_repond404_etTypeInconnu_repond400() {
        insertUser("admin@reports.test", ADMIN, "ADMIN");
        long c1 = insertUser("c1@reports.test", "sub-c1-404", "CLIENT");
        long media = insertMedia("sub-creator-404", "https://res.cloudinary.com/demo/404.jpg", "PHOTO");
        service.signaler(c1, new ReportCommand("MEDIA", media, null));
        client.post().uri("/api/admin/reports/MEDIA/{id}/dismiss", media).exchange().expectStatus().isNoContent();

        // Déjà traité
        client.post().uri("/api/admin/reports/MEDIA/{id}/dismiss", media)
                .exchange()
                .expectStatus().isNotFound()
                .expectBody().jsonPath("$.title").isEqualTo("Aucun signalement ouvert");
        client.post().uri("/api/admin/reports/MEDIA/{id}/delete-content", media)
                .exchange()
                .expectStatus().isNotFound();
        // Jamais signalé
        client.post().uri("/api/admin/reports/REVIEW/999999/dismiss").exchange().expectStatus().isNotFound();
        client.post().uri("/api/admin/reports/ALBUM/1/dismiss").exchange().expectStatus().isBadRequest();
        assertThat(jdbc.sql("SELECT COUNT(*) FROM media WHERE id = :id").param("id", media).query(Long.class).single())
                .isEqualTo(1);
    }

    @Test
    @WithMockUser(username = CLIENT, roles = "CLIENT")
    void traiterUnSignalement_refuseAUnNonAdministrateur403() {
        long clientId = insertUser("client@reports.test", CLIENT, "CLIENT");
        long media = insertMedia("sub-creator-403", "https://res.cloudinary.com/demo/403.jpg", "PHOTO");
        service.signaler(clientId, new ReportCommand("MEDIA", media, null));

        client.post().uri("/api/admin/reports/MEDIA/{id}/delete-content", media).exchange().expectStatus().isForbidden();
        client.post().uri("/api/admin/reports/MEDIA/{id}/dismiss", media).exchange().expectStatus().isForbidden();

        assertThat(resolutions("MEDIA", media)).containsOnly("ouvert");
    }

    /** « RESOLUTION:adminId » de chaque signalement du contenu, ou « ouvert ». */
    private java.util.List<String> resolutions(String targetType, long targetId) {
        return jdbc.sql("""
                SELECT resolution, resolved_by, resolved_at FROM reports
                WHERE target_type = :t AND target_id = :id
                """)
                .param("t", targetType).param("id", targetId)
                .query((rs, n) -> rs.getTimestamp("resolved_at") == null
                        ? "ouvert"
                        : rs.getString("resolution") + ":" + rs.getLong("resolved_by"))
                .list();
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
