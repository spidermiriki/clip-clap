package be.heh.clipclap.users.internal;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import be.heh.clipclap.users.UserAccountView;

@Repository
class UserRepository {

	private final JdbcClient jdbc;

	UserRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	Optional<Long> findIdBySub(String sub) {
		return jdbc.sql("SELECT id FROM users WHERE sub = :sub")
			.param("sub", sub)
			.query(Long.class)
			.optional();
	}

	Optional<UserAccount> findBySub(String sub) {
		return jdbc.sql("SELECT id, email, role, suspended FROM users WHERE sub = :sub")
			.param("sub", sub)
			.query(UserAccount.class)
			.optional();
	}

	/** Parmi ces identifiants, ceux dont le compte est suspendu (#75). */
	Set<Long> findSuspendedIds(Set<Long> userIds) {
		if (userIds.isEmpty()) {
			return Set.of();
		}
		return new HashSet<>(jdbc.sql("SELECT id FROM users WHERE id IN (:ids) AND suspended = true")
			.param("ids", userIds)
			.query(Long.class)
			.list());
	}

	/** Tous les identifiants de comptes suspendus (#98). */
	Set<Long> findAllSuspendedIds() {
		return new HashSet<>(jdbc.sql("SELECT id FROM users WHERE suspended = true")
			.query(Long.class)
			.list());
	}

	/** Nombre de comptes par rôle (#52), chaque rôle présent même à 0. */
	Map<String, Long> countByRole() {
		Map<String, Long> counts = new LinkedHashMap<>();
		for (String role : List.of("CLIENT", "CREATOR", "ADMIN")) {
			counts.put(role, 0L);
		}
		jdbc.sql("SELECT role, COUNT(*) AS total FROM users GROUP BY role")
			.query((rs, n) -> counts.put(rs.getString("role"), rs.getLong("total")))
			.list();
		return counts;
	}

	/** Tous les comptes, du plus récent au plus ancien (#174) ; l'id départage deux dates égales. */
	List<UserAccountView> findAccounts() {
		return jdbc.sql("SELECT id, email, role, suspended, created_at FROM users ORDER BY created_at DESC, id DESC")
			.query((rs, rowNum) -> new UserAccountView(
				rs.getLong("id"),
				rs.getString("email"),
				rs.getString("role"),
				rs.getBoolean("suspended"),
				rs.getObject("created_at", OffsetDateTime.class)))
			.list();
	}

	/** Rôle de ce compte (#174), vide si aucun compte n'a cet identifiant. */
	Optional<String> findRoleById(long userId) {
		return jdbc.sql("SELECT role FROM users WHERE id = :id")
			.param("id", userId)
			.query(String.class)
			.optional();
	}

	/**
	 * Suspend ou réactive un compte (#174).
	 *
	 * @return le nombre de lignes touchées : 1, ou 0 si aucun compte n'a cet identifiant
	 */
	int updateSuspended(long userId, boolean suspended) {
		return jdbc.sql("UPDATE users SET suspended = :suspended WHERE id = :id")
			.param("suspended", suspended)
			.param("id", userId)
			.update();
	}

	/**
	 * Indique si le compte associé à ce {@code sub} est suspendu (#174). Appelée à chaque requête
	 * authentifiée : la recherche passe par l'index unique de {@code sub}. Un {@code sub} sans
	 * compte (inscription en cours) n'est pas suspendu.
	 */
	boolean isSuspendedBySub(String sub) {
		return jdbc.sql("SELECT suspended FROM users WHERE sub = :sub")
			.param("sub", sub)
			.query(Boolean.class)
			.optional()
			.orElse(false);
	}

	/** E-mails de ces utilisateurs (#31), un par identifiant trouvé. */
	Map<Long, String> findEmails(Set<Long> userIds) {
		if (userIds.isEmpty()) {
			return Map.of();
		}
		List<Map.Entry<Long, String>> lignes = jdbc.sql("SELECT id, email FROM users WHERE id IN (:ids)")
			.param("ids", userIds)
			.query((rs, rowNum) -> Map.entry(rs.getLong("id"), rs.getString("email")))
			.list();
		Map<Long, String> emails = new HashMap<>();
		for (var ligne : lignes) {
			emails.put(ligne.getKey(), ligne.getValue());
		}
		return emails;
	}

	/**
	 * Crée le compte avec ce rôle s'il n'existe pas encore, ou met à jour son rôle sinon.
	 * {@code ON CONFLICT} évite un doublon si deux requêtes de la même personne arrivent
	 * en même temps.
	 */
	void upsertRole(String sub, String email, String role) {
		jdbc.sql("""
				INSERT INTO users (sub, email, role)
				VALUES (:sub, :email, :role)
				ON CONFLICT (sub) DO UPDATE SET role = EXCLUDED.role
				""")
			.param("sub", sub)
			.param("email", email)
			.param("role", role)
			.update();
	}

	/** Synchronise le rôle local sur celui du token, qui fait foi. */
	void updateRole(String sub, String role) {
		jdbc.sql("UPDATE users SET role = :role WHERE sub = :sub")
			.param("role", role)
			.param("sub", sub)
			.update();
	}

}
