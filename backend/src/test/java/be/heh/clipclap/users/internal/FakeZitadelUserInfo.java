package be.heh.clipclap.users.internal;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Faux client userinfo pour les tests des autres modules (#146) : {@link ZitadelUserInfoClient}
 * est interne à users, un test de bookings ne peut donc pas le simuler avec {@code @MockitoBean}.
 * À importer avec {@code @Import(FakeZitadelUserInfo.Configuration.class)}, puis à régler avec
 * {@link #repondre(String, String)} avant l'appel à {@code /api/users/me}.
 */
public class FakeZitadelUserInfo extends ZitadelUserInfoClient {

	private volatile ZitadelUserInfoClient.UserInfo reponse;

	FakeZitadelUserInfo() {
		// L'émetteur n'est jamais appelé : fetchUserInfo est remplacé ci-dessous
		super("http://userinfo.invalid");
	}

	/** Ce que renverra userinfo : e-mail obligatoire, rôle null si aucun. */
	public void repondre(String email, String role) {
		this.reponse = new ZitadelUserInfoClient.UserInfo(email, role);
	}

	@Override
	ZitadelUserInfoClient.UserInfo fetchUserInfo(String accessToken) {
		if (reponse == null) {
			throw new IllegalStateException("FakeZitadelUserInfo : appeler repondre() avant /api/users/me");
		}
		return reponse;
	}

	@TestConfiguration(proxyBeanMethods = false)
	public static class Configuration {

		@Bean
		@Primary
		FakeZitadelUserInfo fakeZitadelUserInfo() {
			return new FakeZitadelUserInfo();
		}

	}

}
