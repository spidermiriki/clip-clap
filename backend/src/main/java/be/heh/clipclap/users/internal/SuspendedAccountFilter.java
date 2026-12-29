package be.heh.clipclap.users.internal;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Refuse avec un 403 « Compte suspendu » toute requête {@code /api/**} faite avec le token d'un
 * compte suspendu (#174).
 * <p>
 * Le token reste valide chez Zitadel jusqu'à son expiration : c'est donc notre base qui est
 * consultée à chaque requête, et la suspension prend effet immédiatement. Les visiteurs sans
 * token ne sont pas concernés.
 * <p>
 * Volontairement pas un {@code @Component} : Spring Boot enregistrerait alors ce filtre une
 * seconde fois, en dehors de la chaîne de sécurité. Il est ajouté par {@link SecurityConfig}.
 */
class SuspendedAccountFilter extends OncePerRequestFilter {

	/** Le frontend reconnaît ce titre exact pour afficher la page « Votre compte est suspendu ». */
	private static final String REPONSE = """
			{"title":"Compte suspendu","status":403,"detail":"Votre compte a été suspendu par un administrateur."}""";

	private final UserRepository repository;

	SuspendedAccountFilter(UserRepository repository) {
		this.repository = repository;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		return !request.getRequestURI().startsWith(request.getContextPath() + "/api/");
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication instanceof JwtAuthenticationToken && repository.isSuspendedBySub(authentication.getName())) {
			// Format ProblemDetail (RFC 9457), comme les autres erreurs de l'API
			response.setStatus(HttpServletResponse.SC_FORBIDDEN);
			response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
			response.getOutputStream().write(REPONSE.getBytes(StandardCharsets.UTF_8));
			return;
		}
		chain.doFilter(request, response);
	}

}
