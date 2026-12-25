package be.heh.clipclap.moderation.internal;

import be.heh.clipclap.creators.AlbumService;
import be.heh.clipclap.reputation.ReputationApi;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Contenus signalables (#46), lus par l'API publique du module qui les possède : creators pour les
 * médias, reputation pour les avis. Moderation ne lit ni la table media ni la table reviews.
 */
@Component
class ReportTargets {

    static final String MEDIA = "MEDIA";
    static final String REVIEW = "REVIEW";

    /** Aperçu d'un contenu pour le back-office : URL du média ou texte de l'avis. */
    record Preview(String text, String mediaType) {}

    private final AlbumService albumService;
    private final ReputationApi reputationApi;

    ReportTargets(AlbumService albumService, ReputationApi reputationApi) {
        this.albumService = albumService;
        this.reputationApi = reputationApi;
    }

    static boolean isKnownType(String targetType) {
        return MEDIA.equals(targetType) || REVIEW.equals(targetType);
    }

    /** Suppression par la modération (#48), par l'API du module propriétaire ; sans effet si le contenu a disparu. */
    void delete(String targetType, long targetId) {
        if (MEDIA.equals(targetType)) {
            albumService.deleteMediaByModeration(targetId);
        } else if (REVIEW.equals(targetType)) {
            reputationApi.deleteReviewByModeration(targetId);
        }
    }

    /** Vide si le contenu n'existe pas (ou plus). */
    Optional<Preview> find(String targetType, long targetId) {
        if (MEDIA.equals(targetType)) {
            return albumService.findMedia(targetId).map(photo -> new Preview(photo.url(), photo.mediaType()));
        }
        if (REVIEW.equals(targetType)) {
            return reputationApi.findReview(targetId).map(review -> new Preview(review.comment(), null));
        }
        return Optional.empty();
    }
}
