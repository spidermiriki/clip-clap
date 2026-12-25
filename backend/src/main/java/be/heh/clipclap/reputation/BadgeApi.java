package be.heh.clipclap.reputation;

import java.util.List;

/**
 * Badges automatiques des créateurs (#51), utilisés par {@code catalog} pour le profil public.
 */
public interface BadgeApi {

    /**
     * Badges mérités par ce créateur, calculés à partir des prestations terminées et des avis
     * enregistrés par reputation.
     *
     * @param creatorId identifiant {@code users.id} du créateur
     * @return ses badges dans l'ordre de {@link Badge}, liste vide s'il n'en mérite aucun
     */
    List<Badge> findBadges(long creatorId);
}
