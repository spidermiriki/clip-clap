package be.heh.clipclap.users.internal;

import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Lit l'e-mail et le rôle de l'utilisateur sur l'endpoint userinfo de Zitadel, en un seul appel :
 * l'access token ne contient pas l'e-mail, et ne porte le rôle que si le projet Zitadel l'y ajoute
 * (#146). Appelé seulement quand le compte local n'existe pas encore.
 */
@Component
class ZitadelUserInfoClient {

	private final RestClient restClient;

	ZitadelUserInfoClient(@Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}") String issuer) {
		this.restClient = RestClient.create(issuer);
	}

	/** E-mail (obligatoire) et rôle principal (null si userinfo n'en porte aucun). */
	UserInfo fetchUserInfo(String accessToken) {
		Map<String, Object> userInfo = restClient.get()
			.uri("/oidc/v1/userinfo")
			.headers(headers -> headers.setBearerAuth(accessToken))
			.retrieve()
			.body(new ParameterizedTypeReference<>() {
			});
		Object email = userInfo == null ? null : userInfo.get("email");
		if (email == null) {
			throw new IllegalStateException("Zitadel n'a pas renvoyé d'e-mail : vérifier le scope « email »");
		}
		String role = ZitadelRoleConverter.rolePrincipal(ZitadelRoleConverter.rolesFrom(userInfo));
		return new UserInfo(email.toString(), role);
	}

	record UserInfo(String email, String role) {
	}

}
