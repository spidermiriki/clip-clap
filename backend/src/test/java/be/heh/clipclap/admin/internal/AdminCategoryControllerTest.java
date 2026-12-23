package be.heh.clipclap.admin.internal;

import be.heh.clipclap.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import javax.sql.DataSource;
import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

/** Gestion des catégories de prestation par l'administrateur (#50, scénario 35). */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class AdminCategoryControllerTest {

    @Autowired WebApplicationContext context;
    @Autowired JdbcClient jdbc;
    @Autowired DataSource dataSource;
    RestTestClient client;

    @BeforeEach
    void setUp() {
        client = RestTestClient.bindToApplicationContext(context)
                .configureServer(mockMvc -> mockMvc.apply(springSecurity()))
                .build();
    }

    // ── Droits ──────────────────────────────────────────────────────────────

    @Test
    void sansConnexion_renvoie401() {
        client.post().uri("/api/admin/categories").contentType(MediaType.APPLICATION_JSON)
                .body("{\"name\":\"Drone\"}").exchange().expectStatus().isUnauthorized();
    }

    @Test
    @WithMockUser(roles = "CREATOR")
    void nonAdministrateur_renvoie403() {
        int sport = idOf("Sport");
        client.post().uri("/api/admin/categories").contentType(MediaType.APPLICATION_JSON)
                .body("{\"name\":\"Drone\"}").exchange().expectStatus().isForbidden();
        client.put().uri("/api/admin/categories/{id}", sport).contentType(MediaType.APPLICATION_JSON)
                .body("{\"name\":\"Sports\"}").exchange().expectStatus().isForbidden();
        client.delete().uri("/api/admin/categories/{id}", sport).exchange().expectStatus().isForbidden();
        assertThat(idOf("Sport")).isEqualTo(sport);
    }

    // ── Scénario 35 : une nouvelle catégorie apparaît dans les filtres et les formulaires ──

    @Test
    @WithMockUser(roles = "ADMIN")
    void creer_apparaitDansLaListePubliqueEtSertDeFiltreALaGalerie() {
        client.post().uri("/api/admin/categories").contentType(MediaType.APPLICATION_JSON)
                .body("{\"name\":\"  Drone  \"}")
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.id").isNumber()
                .jsonPath("$.name").isEqualTo("Drone");
        int drone = idOf("Drone");

        client.get().uri("/api/catalog/categories")
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$[?(@.name == 'Drone')].id").isEqualTo(drone);

        long avecDrone = insertCreator("drone@categories.test");
        insertCreator("autre@categories.test");
        jdbc.sql("INSERT INTO creator_categories (creator_id, category_id) VALUES (:c, :cat)")
                .param("c", avecDrone).param("cat", drone).update();
        client.get().uri("/api/catalog/creators?categoryId={id}", drone)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.totalElements").isEqualTo(1)
                .jsonPath("$.items[0].userId").isEqualTo(avecDrone);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void creer_nomDejaPrisSansTenirCompteDeLaCasse_renvoie409() {
        client.post().uri("/api/admin/categories").contentType(MediaType.APPLICATION_JSON)
                .body("{\"name\":\"mariage\"}")
                .exchange()
                .expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.title").isEqualTo("Nom déjà utilisé");
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void nomVideOuTropLong_renvoie400() {
        for (String body : new String[] {"{\"name\":\"   \"}", "{}", "{\"name\":\"" + "x".repeat(101) + "\"}"}) {
            client.post().uri("/api/admin/categories").contentType(MediaType.APPLICATION_JSON)
                    .body(body).exchange().expectStatus().isBadRequest();
        }
        client.put().uri("/api/admin/categories/{id}", idOf("Sport")).contentType(MediaType.APPLICATION_JSON)
                .body("{\"name\":\"\"}").exchange().expectStatus().isBadRequest();
    }

    // ── Renommer ────────────────────────────────────────────────────────────

    @Test
    @WithMockUser(roles = "ADMIN")
    void renommer_changeLeNomPartout() {
        int sport = idOf("Sport");

        client.put().uri("/api/admin/categories/{id}", sport).contentType(MediaType.APPLICATION_JSON)
                .body("{\"name\":\"Sports\"}")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.id").isEqualTo(sport)
                .jsonPath("$.name").isEqualTo("Sports");

        client.get().uri("/api/catalog/categories")
                .exchange()
                .expectBody()
                .jsonPath("$[?(@.name == 'Sports')].id").isEqualTo(sport)
                .jsonPath("$[?(@.name == 'Sport')]").isEmpty();
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void renommer_changerSeulementLaCasseDeSonPropreNom_estAccepte() {
        client.put().uri("/api/admin/categories/{id}", idOf("Clip")).contentType(MediaType.APPLICATION_JSON)
                .body("{\"name\":\"CLIP\"}").exchange().expectStatus().isOk();
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void renommer_avecLeNomDUneAutreCategorie_renvoie409_etInconnue404() {
        client.put().uri("/api/admin/categories/{id}", idOf("Sport")).contentType(MediaType.APPLICATION_JSON)
                .body("{\"name\":\"PORTRAIT\"}").exchange().expectStatus().isEqualTo(409);
        client.put().uri("/api/admin/categories/999999").contentType(MediaType.APPLICATION_JSON)
                .body("{\"name\":\"Inconnue\"}").exchange().expectStatus().isNotFound();
    }

    // ── Supprimer ───────────────────────────────────────────────────────────

    @Test
    @WithMockUser(roles = "ADMIN")
    void supprimerUneCategorieUtilisee_laRetireDesCreateursEtDesPrestations() {
        int sport = idOf("Sport");
        long creator = insertCreator("sport@categories.test");
        jdbc.sql("INSERT INTO creator_categories (creator_id, category_id) VALUES (:c, :cat)")
                .param("c", creator).param("cat", sport).update();
        long offering = jdbc.sql("""
                INSERT INTO offerings (creator_id, name, duration_minutes, base_price, category_id)
                VALUES (:c, 'Match', 90, :p, :cat) RETURNING id
                """)
                .param("c", creator).param("p", new BigDecimal("150.00")).param("cat", sport)
                .query(Long.class).single();

        client.delete().uri("/api/admin/categories/{id}", sport).exchange().expectStatus().isNoContent();

        assertThat(jdbc.sql("SELECT COUNT(*) FROM categories WHERE id = :id").param("id", sport).query(Long.class).single())
                .isZero();
        assertThat(jdbc.sql("SELECT COUNT(*) FROM creator_categories WHERE creator_id = :c").param("c", creator)
                .query(Long.class).single()).isZero();
        assertThat(jdbc.sql("SELECT category_id FROM offerings WHERE id = :id").param("id", offering)
                .query((rs, n) -> rs.getObject(1)).single()).isNull();
        client.delete().uri("/api/admin/categories/{id}", sport).exchange().expectStatus().isNotFound();
    }

    // ── Jeu de départ (data.sql) ────────────────────────────────────────────

    @Test
    void jeuDeDepart_nEstPasReinsereSiLaTableNEstPasVide() {
        jdbc.sql("DELETE FROM categories WHERE name = 'Sport'").update();

        new ResourceDatabasePopulator(new ClassPathResource("data.sql")).execute(dataSource);

        assertThat(jdbc.sql("SELECT COUNT(*) FROM categories WHERE name = 'Sport'").query(Long.class).single()).isZero();
    }

    @Test
    void jeuDeDepart_estInsereSurUneTableVide() {
        jdbc.sql("DELETE FROM categories").update();

        new ResourceDatabasePopulator(new ClassPathResource("data.sql")).execute(dataSource);

        assertThat(jdbc.sql("SELECT name FROM categories ORDER BY name").query(String.class).list())
                .containsExactlyInAnyOrder("Clip", "Mariage", "Portrait", "Produit", "Sport", "Événementiel");
    }

    // ── Données de test ─────────────────────────────────────────────────────

    private int idOf(String name) {
        return jdbc.sql("SELECT id FROM categories WHERE name = :n").param("n", name).query(Integer.class).single();
    }

    private long insertCreator(String email) {
        long id = jdbc.sql("INSERT INTO users (email, sub, role) VALUES (:e, :s, 'CREATOR') RETURNING id")
                .param("e", email).param("s", "sub-" + email).query(Long.class).single();
        jdbc.sql("INSERT INTO creator_profiles (user_id, display_name, validation_status) VALUES (:id, 'Créateur', 'VALIDATED')")
                .param("id", id).update();
        return id;
    }
}
