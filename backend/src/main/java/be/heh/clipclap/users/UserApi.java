package be.heh.clipclap.users;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.security.core.Authentication;

/**
 * API publique du module users, utilisable par les autres modules.
 */
public interface UserApi {

	/**
	 * Identifiant interne de l'utilisateur actuellement authentifié.
	 *
	 * @param authentication authentification de la requête courante, {@code null} si absente
	 * @return l'id de la table {@code users} correspondant au sub du token
	 * @throws UnauthenticatedException si {@code authentication} est {@code null} ou anonyme
	 * @throws UserNotFoundException si aucun compte ne correspond au sub du token
	 */
	long requireCurrentUserId(Authentication authentication);

	/**
	 * Retrouve l'identifiant interne d'un utilisateur à partir de son identifiant Zitadel.
	 *
	 * @param sub claim {@code sub} du token Zitadel
	 * @return l'id de la table {@code users}, ou vide si aucun compte ne correspond
	 */
	Optional<Long> findIdBySub(String sub);

	/**
	 * Parmi ces identifiants d'utilisateurs, ceux dont le compte est suspendu (#75) : un
	 * créateur suspendu ne doit pas apparaître dans la galerie publique (module {@code catalog}).
	 *
	 * @param userIds identifiants à vérifier (table {@code users})
	 * @return le sous-ensemble de {@code userIds} correspondant à des comptes suspendus
	 */
	Set<Long> findSuspendedIds(Set<Long> userIds);

	/**
	 * Tous les identifiants de comptes suspendus (#98) : permet à {@code catalog} d'exclure
	 * les créateurs suspendus sans devoir d'abord charger tous les créateurs validés.
	 *
	 * @return l'ensemble des ids de la table {@code users} où {@code suspended = true}
	 */
	Set<Long> findAllSuspendedIds();

	/**
	 * E-mails de ces utilisateurs (#31) : le créateur voit l'e-mail du client qui a réservé,
	 * seule identité disponible dans {@code users}.
	 *
	 * @param userIds identifiants à résoudre (table {@code users})
	 * @return une entrée par identifiant trouvé ; les identifiants inconnus sont absents
	 */
	Map<Long, String> findEmails(Set<Long> userIds);

	/**
	 * Nombre de comptes par rôle (#52, statistiques du back-office), comptes suspendus compris.
	 *
	 * @return une entrée pour chaque rôle ({@code CLIENT}, {@code CREATOR}, {@code ADMIN}), 0 si aucun compte
	 */
	Map<String, Long> countByRole();

	/**
	 * Tous les comptes, suspendus compris, du plus récent au plus ancien (#174, back-office).
	 *
	 * @return les comptes, liste vide s'il n'y en a aucun
	 */
	List<UserAccountView> findAccounts();

	/**
	 * Suspend un compte (#174) : toutes ses requêtes authentifiées reçoivent ensuite un 403
	 * « Compte suspendu ». Rien n'est supprimé (profil, albums, prestations, réservations, avis).
	 * Sans effet si le compte est déjà suspendu.
	 *
	 * @param userId identifiant du compte (table {@code users})
	 * @throws UserNotFoundException si aucun compte n'a cet identifiant
	 * @throws AdminAccountNotSuspendableException si le compte est celui d'un administrateur
	 */
	void suspend(long userId);

	/**
	 * Réactive un compte suspendu (#174) : l'accès et la visibilité reviennent aussitôt.
	 * Sans effet si le compte est déjà actif.
	 *
	 * @param userId identifiant du compte (table {@code users})
	 * @throws UserNotFoundException si aucun compte n'a cet identifiant
	 */
	void reactivate(long userId);

}
