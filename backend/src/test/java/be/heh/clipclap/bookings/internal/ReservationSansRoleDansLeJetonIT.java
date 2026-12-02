package be.heh.clipclap.bookings.internal;

import be.heh.clipclap.TestcontainersConfiguration;
import be.heh.clipclap.users.internal.FakeZitadelUserInfo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * De bout en bout (#146) : un client dont le rôle est choisi dans Zitadel mais absent du token
 * d'accès voit son compte local créé par /api/users/me (rôle lu dans userinfo), puis réserve.
 * Contrairement aux autres tests de bookings, aucun utilisateur n'est inséré en SQL pour le client
 * et aucun @WithMockUser : le compte passe par le vrai chemin de création.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import({TestcontainersConfiguration.class, FakeZitadelUserInfo.Configuration.class})
class ReservationSansRoleDansLeJetonIT {

    @Autowired RestTestClient client;
    @Autowired JdbcClient jdbc;
    @Autowired FakeZitadelUserInfo userInfo;
    @MockitoBean JwtDecoder jwtDecoder;

    @Test
    void tokenSansRole_usersMePuisReservation_renvoie201() {
        long creator = jdbc.sql("INSERT INTO users (email, sub, role) VALUES ('createur@sans-role.test', 'sub-createur-sans-role', 'CREATOR') RETURNING id")
                .query(Long.class).single();
        jdbc.sql("INSERT INTO creator_profiles (user_id, display_name, validation_status) VALUES (:id, 'Créateur', 'VALIDATED')")
                .param("id", creator).update();
        long offering = jdbc.sql("""
                INSERT INTO offerings (creator_id, name, duration_minutes, base_price)
                VALUES (:c, 'Reportage', 60, :p) RETURNING id
                """).param("c", creator).param("p", new BigDecimal("300.00")).query(Long.class).single();
        long slot = jdbc.sql("""
                INSERT INTO availability_slots (creator_id, starts_at, ends_at)
                VALUES (:c, :d, :f) RETURNING id
                """)
                .param("c", creator)
                .param("d", OffsetDateTime.parse("2030-01-01T09:00+00:00"))
                .param("f", OffsetDateTime.parse("2030-01-01T10:00+00:00"))
                .query(Long.class).single();

        // Token d'accès sans claim de rôles ; le rôle CLIENT n'est connu que de userinfo
        when(jwtDecoder.decode("token-client")).thenReturn(Jwt.withTokenValue("token-client")
                .header("alg", "RS256")
                .subject("sub-client-sans-role")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build());
        userInfo.repondre("client@sans-role.test", "CLIENT");

        client.get().uri("/api/users/me")
                .header("Authorization", "Bearer token-client")
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.id").isNotEmpty().jsonPath("$.role").isEqualTo("CLIENT");

        client.post().uri("/api/bookings")
                .header("Authorization", "Bearer token-client")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("offeringId", offering, "slotId", slot))
                .exchange()
                .expectStatus().isCreated()
                .expectBody().jsonPath("$.status").isEqualTo("EN_ATTENTE");

        assertThat(jdbc.sql("SELECT role FROM users WHERE sub = 'sub-client-sans-role'").query(String.class).single())
                .isEqualTo("CLIENT");
    }
}
