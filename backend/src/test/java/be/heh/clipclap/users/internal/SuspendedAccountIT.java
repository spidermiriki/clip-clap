package be.heh.clipclap.users.internal;

import static org.mockito.Mockito.when;

import java.time.Instant;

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

import be.heh.clipclap.TestcontainersConfiguration;
import be.heh.clipclap.users.UserApi;

/**
 * Scénario 39 (#174), de bout en bout côté API : un compte suspendu reçoit un 403
 * « Compte suspendu », puis retrouve son accès une fois réactivé. Seul le décodeur de tokens
 * est simulé : la chaîne de sécurité et la base sont réelles.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import(TestcontainersConfiguration.class)
class SuspendedAccountIT {

	@Autowired
	RestTestClient client;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	UserApi userApi;

	@MockitoBean
	JwtDecoder jwtDecoder;

	@Test
	void compteSuspendu_recoit403CompteSuspendu() {
		long id = insertUser("suspendu-403");
		userApi.suspend(id);

		get("/api/users/me", "suspendu-403")
			.expectStatus().isForbidden()
			.expectHeader().contentTypeCompatibleWith("application/problem+json")
			.expectBody()
			.jsonPath("$.title").isEqualTo("Compte suspendu")
			.jsonPath("$.status").isEqualTo(403);
	}

	@Test
	void compteSuspendu_estRefuseAussiSurLesRoutesDesAutresModules() {
		long id = insertUser("suspendu-ailleurs");
		userApi.suspend(id);

		// Route publique, mais appelée avec le token d'un compte suspendu
		get("/api/catalog/categories", "suspendu-ailleurs")
			.expectStatus().isForbidden()
			.expectBody().jsonPath("$.title").isEqualTo("Compte suspendu");
	}

	@Test
	void compteReactive_retrouveSonAcces() {
		long id = insertUser("reactive");
		userApi.suspend(id);
		get("/api/users/me", "reactive").expectStatus().isForbidden();

		userApi.reactivate(id);

		get("/api/users/me", "reactive")
			.expectStatus().isOk()
			.expectBody().jsonPath("$.suspended").isEqualTo(false);
	}

	@Test
	void compteActif_estAccepte() {
		insertUser("actif-suspension");

		get("/api/users/me", "actif-suspension").expectStatus().isOk();
	}

	@Test
	void visiteurSansToken_accedeToujoursALaGalerie() {
		client.get().uri("/api/catalog/categories")
			.exchange()
			.expectStatus().isOk();
	}

	/** Appelle la route avec un token dont le {@code sub} est donné, sans claim de rôles. */
	private RestTestClient.ResponseSpec get(String uri, String sub) {
		String token = "token-" + sub;
		when(jwtDecoder.decode(token)).thenReturn(Jwt.withTokenValue(token)
			.header("alg", "RS256")
			.subject(sub)
			.issuedAt(Instant.now())
			.expiresAt(Instant.now().plusSeconds(300))
			.build());
		return client.get().uri(uri)
			.header("Authorization", "Bearer " + token)
			.exchange();
	}

	private long insertUser(String sub) {
		return jdbc.sql("INSERT INTO users (email, sub, role) VALUES (:email, :sub, 'CLIENT') RETURNING id")
			.param("email", sub + "@example.com")
			.param("sub", sub)
			.query(Long.class)
			.single();
	}

}
