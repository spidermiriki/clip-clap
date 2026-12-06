package be.heh.clipclap.users;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.transaction.annotation.Transactional;

import be.heh.clipclap.TestcontainersConfiguration;

@ApplicationModuleTest
@Transactional
@Import(TestcontainersConfiguration.class)
class UserApiTest {

	@Autowired
	UserApi userApi;

	@Autowired
	JdbcClient jdbc;

	@Test
	void findIdBySub_subConnu_renvoieIdDeLUtilisateur() {
		long id = insertUser("alice@example.com", "zitadel-sub-alice");

		assertThat(userApi.findIdBySub("zitadel-sub-alice")).contains(id);
	}

	@Test
	void findIdBySub_subInconnu_renvoieVide() {
		insertUser("bob@example.com", "zitadel-sub-bob");

		assertThat(userApi.findIdBySub("zitadel-sub-inconnu")).isEmpty();
	}

	@Test
	void findSuspendedIds_quelquesSuspendus_renvoieSeulementCeuxLa() {
		long suspendu = insertUser("suspendu@example.com", "zitadel-sub-suspendu", true);
		long actif = insertUser("actif@example.com", "zitadel-sub-actif", false);

		assertThat(userApi.findSuspendedIds(Set.of(suspendu, actif))).containsExactly(suspendu);
	}

	@Test
	void findSuspendedIds_aucunSuspenduParmiLesIdsDemandes_renvoieVide() {
		long actif = insertUser("actif2@example.com", "zitadel-sub-actif2", false);

		assertThat(userApi.findSuspendedIds(Set.of(actif))).isEmpty();
	}

	@Test
	void findSuspendedIds_ensembleVide_renvoieVide() {
		assertThat(userApi.findSuspendedIds(Set.of())).isEmpty();
	}

	@Test
	void findAllSuspendedIds_quelquesSuspendus_renvoieSeulementCeuxLa() {
		long suspendu = insertUser("suspendu2@example.com", "zitadel-sub-suspendu2", true);
		insertUser("actif3@example.com", "zitadel-sub-actif3", false);

		assertThat(userApi.findAllSuspendedIds()).containsExactly(suspendu);
	}

	@Test
	void findAllSuspendedIds_aucunSuspendu_renvoieVide() {
		insertUser("actif4@example.com", "zitadel-sub-actif4", false);

		assertThat(userApi.findAllSuspendedIds()).isEmpty();
	}

	@Test
	void findEmails_quelquesIdentifiantsConnus_renvoieUneEntreeParIdentifiantTrouve() {
		long alice = insertUser("alice2@example.com", "zitadel-sub-alice2");
		long bob = insertUser("bob2@example.com", "zitadel-sub-bob2");

		assertThat(userApi.findEmails(Set.of(alice, bob, 999_999L)))
				.containsOnly(java.util.Map.entry(alice, "alice2@example.com"), java.util.Map.entry(bob, "bob2@example.com"));
	}

	@Test
	void findEmails_ensembleVide_renvoieVide() {
		assertThat(userApi.findEmails(Set.of())).isEmpty();
	}

	@Test
	void requireCurrentUserId_subConnu_renvoieIdDeLUtilisateur() {
		long id = insertUser("carol@example.com", "zitadel-sub-carol");
		var auth = new UsernamePasswordAuthenticationToken("zitadel-sub-carol", null);

		assertThat(userApi.requireCurrentUserId(auth)).isEqualTo(id);
	}

	@Test
	void requireCurrentUserId_authentificationNulle_leveUnauthenticatedException() {
		assertThatThrownBy(() -> userApi.requireCurrentUserId(null))
				.isInstanceOf(UnauthenticatedException.class);
	}

	@Test
	void requireCurrentUserId_authentificationAnonyme_leveUnauthenticatedException() {
		var auth = new AnonymousAuthenticationToken(
				"key", "anonymousUser", List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS")));

		assertThatThrownBy(() -> userApi.requireCurrentUserId(auth))
				.isInstanceOf(UnauthenticatedException.class);
	}

	@Test
	void requireCurrentUserId_subInconnu_leveUserNotFoundException() {
		var auth = new UsernamePasswordAuthenticationToken("zitadel-sub-inconnu-carol", null);

		assertThatThrownBy(() -> userApi.requireCurrentUserId(auth))
				.isInstanceOf(UserNotFoundException.class);
	}

	private long insertUser(String email, String sub) {
		return insertUser(email, sub, false);
	}

	private long insertUser(String email, String sub, boolean suspended) {
		return jdbc.sql("""
				INSERT INTO users (email, sub, role, suspended)
				VALUES (:email, :sub, 'CLIENT', :suspended)
				RETURNING id
				""")
			.param("email", email)
			.param("sub", sub)
			.param("suspended", suspended)
			.query(Long.class)
			.single();
	}

}
