package be.heh.clipclap.admin.internal;

import be.heh.clipclap.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

/**
 * Statistiques de la plateforme pour l'administrateur (#52, scénario 39 bis). La base de test peut contenir des
 * données d'autres tests : les comptages sont vérifiés par différence avant / après insertion.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class AdminStatsControllerTest {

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
        client.get().uri("/api/admin/stats").exchange().expectStatus().isUnauthorized();
    }

    @Test
    @WithMockUser(roles = "CREATOR")
    void nonAdministrateur_renvoie403() {
        client.get().uri("/api/admin/stats").exchange().expectStatus().isForbidden();
    }

    // ── Contenu ─────────────────────────────────────────────────────────────

    @Test
    @WithMockUser(roles = "ADMIN")
    void chaqueRoleStatutEtValidation_toujoursPresents_dansLOrdre() {
        Map<String, Object> stats = stats();

        assertThat(section(stats, "usersByRole").keySet()).containsExactly("CLIENT", "CREATOR", "ADMIN");
        assertThat(section(stats, "bookingsByStatus").keySet())
                .containsExactly("EN_ATTENTE", "CONFIRMEE", "REFUSEE", "ANNULEE", "EXPIREE", "TERMINEE");
        assertThat(section(stats, "creatorsByValidation").keySet()).containsExactly("PENDING", "VALIDATED", "REJECTED");
        assertThat(stats).containsKey("suspendedUsers");
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void comptesParRole_suspendusCompris() {
        Map<String, Object> avant = stats();

        insertUser("client1@stats.test", "CLIENT", false);
        insertUser("client2@stats.test", "CLIENT", true);
        insertUser("admin@stats.test", "ADMIN", false);

        Map<String, Object> apres = stats();
        assertThat(ecart(avant, apres, "usersByRole", "CLIENT")).isEqualTo(2);
        assertThat(ecart(avant, apres, "usersByRole", "CREATOR")).isZero();
        assertThat(ecart(avant, apres, "usersByRole", "ADMIN")).isEqualTo(1);
        assertThat(nombre(apres.get("suspendedUsers")) - nombre(avant.get("suspendedUsers"))).isEqualTo(1);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void createursParStatutDeValidation() {
        Map<String, Object> avant = stats();

        insertCreator("attente1@stats.test", "PENDING");
        insertCreator("attente2@stats.test", "PENDING");
        insertCreator("valide@stats.test", "VALIDATED");
        insertCreator("refuse@stats.test", "REJECTED");

        Map<String, Object> apres = stats();
        assertThat(ecart(avant, apres, "creatorsByValidation", "PENDING")).isEqualTo(2);
        assertThat(ecart(avant, apres, "creatorsByValidation", "VALIDATED")).isEqualTo(1);
        assertThat(ecart(avant, apres, "creatorsByValidation", "REJECTED")).isEqualTo(1);
        assertThat(ecart(avant, apres, "usersByRole", "CREATOR")).isEqualTo(4);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void reservationsParStatut_unPackCompteUneReservationParCreneau() {
        Map<String, Object> avant = stats();
        long client = insertUser("client@stats.test", "CLIENT", false);
        long createur = insertCreator("createur@stats.test", "VALIDATED");

        insertBooking(client, createur, "EN_ATTENTE", null);
        insertBooking(client, createur, "TERMINEE", null);
        long pack = jdbc.sql("INSERT INTO booking_packs (client_id, creator_id) VALUES (:c, :cr) RETURNING id")
                .param("c", client).param("cr", createur).query(Long.class).single();
        for (int i = 0; i < 3; i++) {
            insertBooking(client, createur, "CONFIRMEE", pack);
        }

        Map<String, Object> apres = stats();
        assertThat(ecart(avant, apres, "bookingsByStatus", "EN_ATTENTE")).isEqualTo(1);
        assertThat(ecart(avant, apres, "bookingsByStatus", "CONFIRMEE")).isEqualTo(3);
        assertThat(ecart(avant, apres, "bookingsByStatus", "TERMINEE")).isEqualTo(1);
        assertThat(ecart(avant, apres, "bookingsByStatus", "REFUSEE")).isZero();
    }

    // ── Outils ──────────────────────────────────────────────────────────────

    private Map<String, Object> stats() {
        return client.get().uri("/api/admin/stats")
                .exchange()
                .expectStatus().isOk()
                .expectBody(new ParameterizedTypeReference<Map<String, Object>>() {})
                .returnResult().getResponseBody();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> section(Map<String, Object> stats, String nom) {
        return (Map<String, Object>) stats.get(nom);
    }

    private static long ecart(Map<String, Object> avant, Map<String, Object> apres, String nom, String cle) {
        return nombre(section(apres, nom).get(cle)) - nombre(section(avant, nom).get(cle));
    }

    private static long nombre(Object valeur) {
        return ((Number) valeur).longValue();
    }

    private long insertUser(String email, String role, boolean suspended) {
        return jdbc.sql("INSERT INTO users (email, sub, role, suspended) VALUES (:email, :sub, :role, :suspended) RETURNING id")
                .param("email", email).param("sub", "sub-" + email).param("role", role).param("suspended", suspended)
                .query(Long.class).single();
    }

    private long insertCreator(String email, String status) {
        long id = insertUser(email, "CREATOR", false);
        jdbc.sql("INSERT INTO creator_profiles (user_id, display_name, validation_status) VALUES (:id, :name, :status)")
                .param("id", id).param("name", email).param("status", status)
                .update();
        return id;
    }

    private void insertBooking(long client, long creator, String status, Long pack) {
        jdbc.sql("""
                INSERT INTO bookings (client_id, creator_id, status, booking_pack_id)
                VALUES (:client, :creator, :status, :pack)
                """)
                .param("client", client).param("creator", creator).param("status", status).param("pack", pack)
                .update();
    }
}
