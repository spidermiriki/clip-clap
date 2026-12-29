package be.heh.clipclap.admin.internal;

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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

/**
 * Comptes du back-office (#174, scénario 39) : routes et codes de retour. La logique de suspension
 * est testée dans le module users ({@code UserApiTest}) ; le refus des requêtes d'un compte suspendu
 * est vérifié de bout en bout par {@link AdminSuspensionIT}.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class AdminUserControllerTest {

    @Autowired WebApplicationContext context;
    @Autowired JdbcClient jdbc;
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
        client.get().uri("/api/admin/users").exchange().expectStatus().isUnauthorized();
        client.post().uri("/api/admin/users/1/suspend").exchange().expectStatus().isUnauthorized();
    }

    @Test
    @WithMockUser(roles = "CREATOR")
    void nonAdministrateur_renvoie403() {
        long cible = insertUser("cible@admin-users.test", "CLIENT");

        client.get().uri("/api/admin/users").exchange().expectStatus().isForbidden();
        client.post().uri("/api/admin/users/{id}/suspend", cible).exchange().expectStatus().isForbidden();
        assertThat(suspendu(cible)).isFalse();
    }

    // ── Liste ───────────────────────────────────────────────────────────────

    @Test
    @WithMockUser(roles = "ADMIN")
    void liste_comptesAvecRoleEtSuspension_sansLeSub() {
        long client1 = insertUser("liste@admin-users.test", "CLIENT");
        jdbc.sql("UPDATE users SET suspended = TRUE WHERE id = :id").param("id", client1).update();

        client.get().uri("/api/admin/users")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$[?(@.id == %d)].email".formatted(client1)).isEqualTo("liste@admin-users.test")
                .jsonPath("$[?(@.id == %d)].role".formatted(client1)).isEqualTo("CLIENT")
                .jsonPath("$[?(@.id == %d)].suspended".formatted(client1)).isEqualTo(true)
                .jsonPath("$[?(@.id == %d)].createdAt".formatted(client1)).exists()
                .jsonPath("$[0].sub").doesNotExist();
    }

    // ── Suspension et réactivation ──────────────────────────────────────────

    @Test
    @WithMockUser(roles = "ADMIN")
    void suspendre_puisReactiver_renvoie204() {
        long cible = insertUser("cible@admin-users.test", "CREATOR");

        client.post().uri("/api/admin/users/{id}/suspend", cible).exchange().expectStatus().isNoContent();
        assertThat(suspendu(cible)).isTrue();
        // Idempotent : suspendre un compte déjà suspendu ne change rien
        client.post().uri("/api/admin/users/{id}/suspend", cible).exchange().expectStatus().isNoContent();

        client.post().uri("/api/admin/users/{id}/reactivate", cible).exchange().expectStatus().isNoContent();
        assertThat(suspendu(cible)).isFalse();
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void suspendreUnAdministrateur_renvoie409() {
        long admin = insertUser("autre-admin@admin-users.test", "ADMIN");

        client.post().uri("/api/admin/users/{id}/suspend", admin)
                .exchange()
                .expectStatus().isEqualTo(409)
                .expectBody()
                .jsonPath("$.title").isEqualTo("Compte administrateur");
        assertThat(suspendu(admin)).isFalse();
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void compteInconnu_renvoie404() {
        client.post().uri("/api/admin/users/{id}/suspend", 999_999_999L)
                .exchange()
                .expectStatus().isNotFound()
                .expectBody()
                .jsonPath("$.title").isEqualTo("Compte introuvable");
        client.post().uri("/api/admin/users/{id}/reactivate", 999_999_999L)
                .exchange()
                .expectStatus().isNotFound();
    }

    private boolean suspendu(long id) {
        return jdbc.sql("SELECT suspended FROM users WHERE id = :id").param("id", id).query(Boolean.class).single();
    }

    private long insertUser(String email, String role) {
        return jdbc.sql("INSERT INTO users (email, sub, role) VALUES (:email, :sub, :role) RETURNING id")
                .param("email", email).param("sub", "sub-" + email).param("role", role)
                .query(Long.class).single();
    }
}
