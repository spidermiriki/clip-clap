package be.heh.clipclap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

/**
 * Scénarios 15 et 16 vus depuis l'agenda du client (#175) : une réservation confirmée retire le
 * créneau des créneaux proposés, un refus le libère. Contrairement à {@code AvailabilityApiTest},
 * où un mock remplace les réservations, tous les modules sont réels et l'on ne passe que par les
 * routes REST, avec le client et le créateur authentifiés tour à tour.
 * <p>
 * Volontairement sans {@code @Transactional} : chaque requête valide sa propre transaction, comme
 * en production (les écouteurs de reputation s'exécutent après le commit). Les données sont donc
 * supprimées à la main.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ConfirmationRetireLeCreneauIT {

    private static final String CLIENT_SUB = "sub-client-confirmation-it";
    private static final String CREATEUR_SUB = "sub-createur-confirmation-it";
    /** Le 4 mars 2030, en heure de Bruxelles (UTC+1) : loin dans le futur, préavis respecté. */
    private static final String JOUR = "2030-03-04";

    @Autowired WebApplicationContext context;
    @Autowired JdbcClient jdbc;

    private RestTestClient commeClient;
    private RestTestClient commeCreateur;
    private long clientId;
    private long createurId;
    private long offering;

    @BeforeEach
    void insererLesDonnees() {
        commeClient = clientAuthentifie(CLIENT_SUB, "CLIENT");
        commeCreateur = clientAuthentifie(CREATEUR_SUB, "CREATOR");

        clientId = insertUser("client@confirmation.it", CLIENT_SUB, "CLIENT");
        createurId = insertUser("createur@confirmation.it", CREATEUR_SUB, "CREATOR");
        jdbc.sql("INSERT INTO creator_profiles (user_id, display_name, validation_status) VALUES (:id, 'Créateur IT', 'VALIDATED')")
                .param("id", createurId).update();
        jdbc.sql("INSERT INTO scheduling_settings (creator_id, min_notice_hours, buffer_minutes) VALUES (:c, 0, 0)")
                .param("c", createurId).update();
        offering = jdbc.sql("""
                INSERT INTO offerings (creator_id, name, duration_minutes, base_price)
                VALUES (:c, 'Séance', 60, 100.00) RETURNING id
                """).param("c", createurId).query(Long.class).single();
    }

    @AfterEach
    void supprimerLesDonnees() {
        // Les réservations d'abord : leur historique référence les utilisateurs sans cascade
        jdbc.sql("DELETE FROM bookings WHERE creator_id = :c").param("c", createurId).update();
        jdbc.sql("DELETE FROM users WHERE id IN (:ids)").param("ids", List.of(clientId, createurId)).update();
    }

    @Test
    void scenario15_confirmee_leCreneauNEstPlusPropose() {
        long creneau = insertSlot("2030-03-04T09:00Z");
        assertThat(creneauxProposes()).containsExactly(creneau);

        long reservation = reserver(creneau);
        assertThat(creneauxProposes()).as("dès la demande, en attente").doesNotContain(creneau);

        commeCreateur.post().uri("/api/bookings/{id}/accept", reservation)
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.status").isEqualTo("CONFIRMEE");
        assertThat(creneauxProposes()).as("après la confirmation").doesNotContain(creneau);
    }

    @Test
    void scenario16_refusee_leCreneauEstDenouveauPropose() {
        long creneau = insertSlot("2030-03-04T13:00Z");
        long reservation = reserver(creneau);
        assertThat(creneauxProposes()).doesNotContain(creneau);

        commeCreateur.post().uri("/api/bookings/{id}/refuse", reservation)
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.status").isEqualTo("REFUSEE");
        assertThat(creneauxProposes()).containsExactly(creneau);
    }

    // ── Outils ──────────────────────────────────────────────────────────────

    private RestTestClient clientAuthentifie(String sub, String role) {
        return RestTestClient.bindToApplicationContext(context)
                .configureServer(mockMvc -> mockMvc.apply(springSecurity())
                        .defaultRequest(MockMvcRequestBuilders.get("/").with(user(sub).roles(role))))
                .build();
    }

    /** Identifiants des créneaux que le client se voit proposer ce jour-là. */
    private List<Long> creneauxProposes() {
        List<Map<String, Object>> creneaux = commeClient.get()
                .uri("/api/offerings/creators/{id}/slots?date={jour}", createurId, JOUR)
                .exchange()
                .expectStatus().isOk()
                .expectBody(new ParameterizedTypeReference<List<Map<String, Object>>>() {})
                .returnResult().getResponseBody();
        return creneaux.stream().map(c -> ((Number) c.get("id")).longValue()).toList();
    }

    private long reserver(long creneau) {
        Map<String, Object> reservation = commeClient.post().uri("/api/bookings")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("offeringId", offering, "slotId", creneau, "optionIds", List.of()))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(new ParameterizedTypeReference<Map<String, Object>>() {})
                .returnResult().getResponseBody();
        assertThat(reservation).containsEntry("status", "EN_ATTENTE");
        return ((Number) reservation.get("id")).longValue();
    }

    private long insertSlot(String debut) {
        OffsetDateTime start = OffsetDateTime.parse(debut);
        return jdbc.sql("INSERT INTO availability_slots (creator_id, starts_at, ends_at) VALUES (:c, :s, :e) RETURNING id")
                .param("c", createurId).param("s", start).param("e", start.plusHours(1))
                .query(Long.class).single();
    }

    private long insertUser(String email, String sub, String role) {
        return jdbc.sql("INSERT INTO users (email, sub, role) VALUES (:email, :sub, :role) RETURNING id")
                .param("email", email).param("sub", sub).param("role", role)
                .query(Long.class).single();
    }
}
