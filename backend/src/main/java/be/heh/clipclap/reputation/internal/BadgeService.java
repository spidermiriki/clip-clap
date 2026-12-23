package be.heh.clipclap.reputation.internal;

import be.heh.clipclap.reputation.Badge;
import be.heh.clipclap.reputation.BadgeApi;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Calcul des badges (#51) à chaque lecture, sans table ni tâche planifiée : un badge apparaît ou
 * disparaît dès que les données qui le fondent changent.
 */
@Service
@Transactional(readOnly = true)
class BadgeService implements BadgeApi {

    /** « Nouveau » : strictement moins de prestations terminées que ce seuil. */
    static final long NOUVEAU_MAX_PRESTATIONS = 3;
    /** « Top créateur » : au moins ce nombre d'avis… */
    static final long TOP_MIN_AVIS = 10;
    /** … et une note moyenne d'au moins cette valeur. */
    static final BigDecimal TOP_NOTE_MIN = new BigDecimal("4.5");

    private final BadgeRepository badges;

    BadgeService(BadgeRepository badges) {
        this.badges = badges;
    }

    @Override
    public List<Badge> findBadges(long creatorId) {
        List<Badge> result = new ArrayList<>();
        if (badges.countCompleted(creatorId) < NOUVEAU_MAX_PRESTATIONS) {
            result.add(Badge.NOUVEAU);
        }
        BadgeRepository.ReviewStats avis = badges.reviewStats(creatorId);
        if (avis.count() >= TOP_MIN_AVIS && avis.average().compareTo(TOP_NOTE_MIN) >= 0) {
            result.add(Badge.TOP_CREATEUR);
        }
        return result;
    }
}
