package be.heh.clipclap.reputation;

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
     */
    GlobalStats findGlobalStats();
}
