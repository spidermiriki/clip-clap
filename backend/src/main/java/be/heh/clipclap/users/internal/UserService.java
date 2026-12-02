package be.heh.clipclap.users.internal;

import java.util.Optional;
import java.util.Set;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

@Service
class UserService {

	/** Rôles qu'un inscrit peut choisir lui-même ; ADMIN s'attribue autrement. */
	private static final Set<String> ROLES_ATTRIBUABLES = Set.of("CLIENT", "CREATOR");

	private final UserRepository repository;

	private final ZitadelUserInfoClient userInfoClient;

	private final ZitadelRoleClient roleClient;

	UserService(UserRepository repository, ZitadelUserInfoClient userInfoClient, ZitadelRoleClient roleClient) {
		this.repository = repository;
		this.userInfoClient = userInfoClient;
		this.roleClient = roleClient;
	}

	/**
	 * Renvoie le compte local de l'utilisateur connecté. Le rôle vient du token, ou à défaut de
	 * userinfo à la création du compte (#146), jamais d'une valeur par défaut : un nouvel inscrit
	 * sans rôle encore choisi n'est pas inséré en base
	 * (la colonne {@code role} est {@code NOT NULL}) et reçoit un compte avec {@code role: null}.
	 * Si le rôle du token diffère de celui enregistré, le token fait foi (le rôle se choisit
	 * dans Zitadel) et la base est synchronisée.
	 */
	UserAccount findOrCreate(Jwt jwt) {
		String sub = jwt.getSubject();
		String roleDuToken = rolePrincipal(jwt);
		Optional<UserAccount> compte = repository.findBySub(sub);

		if (compte.isPresent()) {
			UserAccount existant = compte.get();
			if (roleDuToken != null && !roleDuToken.equals(existant.role())) {
				repository.updateRole(sub, roleDuToken);
				return repository.findBySub(sub).orElseThrow();
			}
			return existant;
		}

		// Compte absent : le rôle peut manquer au token (le projet Zitadel ne l'y ajoute pas
		// toujours) alors qu'il est déjà choisi. Userinfo donne l'e-mail et le rôle en un appel (#146).
		ZitadelUserInfoClient.UserInfo userInfo = userInfoClient.fetchUserInfo(jwt.getTokenValue());
		String role = roleDuToken != null ? roleDuToken : userInfo.role();
		if (role == null) {
			// Inscription pas terminée : aucun rôle nulle part, rien n'est inséré
			return new UserAccount(null, null, null, false);
		}
		repository.upsertRole(sub, userInfo.email(), role);
		return repository.findBySub(sub).orElseThrow();
	}

	/**
	 * Attribue le rôle choisi à l'inscription : dans Zitadel d'abord (source de vérité des
	 * rôles), puis dans notre base. Un admin ne s'auto-attribue jamais son rôle (400), et le
	 * rôle ne se choisit qu'une seule fois (409 si le token en porte déjà un).
	 */
	UserAccount choisirRole(Jwt jwt, String roleChoisi) {
		if (!ZitadelRoleConverter.rolesFrom(jwt).isEmpty()) {
			throw new RoleDejaChoisiException();
		}
		if (roleChoisi == null || !ROLES_ATTRIBUABLES.contains(roleChoisi)) {
			throw new RoleInvalideException(roleChoisi);
		}

		String sub = jwt.getSubject();
		String email = repository.findBySub(sub)
			.map(UserAccount::email)
			.orElseGet(() -> userInfoClient.fetchUserInfo(jwt.getTokenValue()).email());

		roleClient.assignRole(sub, roleChoisi);
		repository.upsertRole(sub, email, roleChoisi);
		return repository.findBySub(sub).orElseThrow();
	}

	/** Rôle à retenir si le token en porte plusieurs : ADMIN prime sur CREATOR puis CLIENT. */
	private static String rolePrincipal(Jwt jwt) {
		return ZitadelRoleConverter.rolePrincipal(ZitadelRoleConverter.rolesFrom(jwt));
	}

}
