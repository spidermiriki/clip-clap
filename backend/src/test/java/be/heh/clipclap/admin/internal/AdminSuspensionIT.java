package be.heh.clipclap.admin.internal;

import be.heh.clipclap.TestcontainersConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.when;

/**
 * Scénario 39 (#174) de bout en bout, uniquement par les routes REST : l'administrateur suspend un
 * créateur depuis le back-office ; le créateur reçoit alors un 403 « Compte suspendu » et son profil
 * disparaît de la galerie ; une fois réactivé, tout revient. Seul le décodeur de tokens est simulé
 * (comme dans {@code SuspendedAccountIT}) : la chaîne de sécurité et la base sont réelles. Test non
 * transactionnel : il supprime ses données à la fin.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import(TestcontainersConfiguration.class)
class AdminSuspensionIT {

    static final String ADMIN = "sub-admin@suspension-it.test";
    static final String CREATEUR = "sub-createur@suspension-it.test";
    static final String VILLE = "VilleSuspensionIT";

    @Autowired RestTestClient client;
    @Autowired JdbcClient jdbc;
    @MockitoBean JwtDecoder jwtDecoder;

    @AfterEach
    void nettoyer() {
        jdbc.sql("DELETE FROM users WHERE sub IN (:subs)").param("subs", List.of(ADMIN, CREATEUR)).update();
    }

    @Test
    void suspendreUnCreateur_bloqueSonCompteEtLeRetireDeLaGalerie_puisReactiver_retablitTout() {
        insertUser("admin@suspension-it.test", ADMIN, "ADMIN");
        long createur = insertUser("createur@suspension-it.test", CREATEUR, "CREATOR");
        jdbc.sql("""
                INSERT INTO creator_profiles (user_id, display_name, city, validation_status)
                VALUES (:id, 'Créateur suspendu', :ville, 'VALIDATED')
                """)
                .param("id", createur).param("ville", VILLE).update();

        requete("GET", "/api/users/me", CREATEUR, "CREATOR").expectStatus().isOk();
        galerieContient(true);

        requete("POST", "/api/admin/users/" + createur + "/suspend", ADMIN, "ADMIN").expectStatus().isNoContent();

        requete("GET", "/api/users/me", CREATEUR, "CREATOR")
                .expectStatus().isForbidden()
                .expectBody()
                .jsonPath("$.title").isEqualTo("Compte suspendu");
        galerieContient(false);
        client.get().uri("/api/catalog/creators/{id}", createur).exchange().expectStatus().isNotFound();

        requete("POST", "/api/admin/users/" + createur + "/reactivate", ADMIN, "ADMIN").expectStatus().isNoContent();

        requete("GET", "/api/users/me", CREATEUR, "CREATOR").expectStatus().isOk();
        galerieContient(true);
    }

    /** Galerie publique, vue d'un visiteur sans token, filtrée sur la ville unique du créateur de test. */
    private void galerieContient(boolean present) {
        client.get().uri("/api/catalog/creators?city={ville}", VILLE)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.totalElements").isEqualTo(present ? 1 : 0);
    }

    private RestTestClient.ResponseSpec requete(String methode, String uri, String sub, String role) {
        String token = "token-" + sub;
        when(jwtDecoder.decode(token)).thenReturn(Jwt.withTokenValue(token)
                .header("alg", "RS256")
                .subject(sub)
                .claim("urn:zitadel:iam:org:project:roles", Map.of(role, Map.of()))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build());
        var spec = "POST".equals(methode) ? client.post().uri(uri) : client.get().uri(uri);
        return spec.header("Authorization", "Bearer " + token).exchange();
    }

    private long insertUser(String email, String sub, String role) {
        return jdbc.sql("INSERT INTO users (email, sub, role) VALUES (:email, :sub, :role) RETURNING id")
                .param("email", email).param("sub", sub).param("role", role)
                .query(Long.class).single();
    }
}
