package be.heh.clipclap.reputation;

import be.heh.clipclap.reputation.CreatorReviews.PublicReview;

import java.util.Optional;
import java.util.Set;

/**
 * API publique du module reputation, utilisable par les autres modules.
 */
public interface ReputationApi {

    /**
     * Avis publiés sur un créateur (#45), du plus récent au plus ancien, avec leur note moyenne.
     *
     * @param creatorId identifiant {@code users.id} du créateur
     * @return ses avis ; une liste vide et une moyenne {@code null} s'il n'en a aucun
     */
    CreatorReviews findCreatorReviews(long creatorId);

    /**
     * Chiffres globaux affichés sur l'accueil (#163) : prestations terminées, note moyenne et délai
     * moyen de réponse des créateurs, calculés sur les données de reputation.
     *
     * @param excludedCreatorIds créateurs dont les avis et les délais de réponse ne comptent pas
     *                           (suspendus, donc absents de la galerie) ; leurs prestations terminées
     *                           restent comptées, puisqu'elles ont eu lieu
     */
    GlobalStats findGlobalStats(Set<Long> excludedCreatorIds);

    /**
     * Un avis publié (#46) : le module moderation vérifie qu'il existe avant de le laisser signaler,
     * et affiche son texte dans le back-office, sans lire la table reviews.
     *
     * @param reviewId identifiant de l'avis
     * @return l'avis tel qu'affiché sur le profil public, vide s'il n'existe pas (ou plus)
     */
    Optional<PublicReview> findReview(long reviewId);

    /**
     * Supprime un avis signalé, à la demande de l'administrateur (#48). Le client ne peut plus laisser
     * d'avis sur cette réservation, même dans les 30 jours. Sans effet si l'avis n'existe plus.
     */
    void deleteReviewByModeration(long reviewId);
}
