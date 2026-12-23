package be.heh.clipclap.moderation.internal;

import be.heh.clipclap.creators.AlbumService;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Contenus signalables (#46), lus par l'API publique du module qui les possède : moderation ne lit
 * ni la table media ni la table reviews.
 */
@Component
class ReportTargets {

    static final String MEDIA = "MEDIA";
    static final String REVIEW = "REVIEW";

    /** Aperçu d'un contenu pour le back-office : URL du média ou texte de l'avis. */
    record Preview(String text, String mediaType) {}

    private final AlbumService albumService;

    ReportTargets(AlbumService albumService) {
        this.albumService = albumService;
    }

    static boolean isKnownType(String targetType) {
        return MEDIA.equals(targetType);
    }

    /** Vide si le contenu n'existe pas (ou plus). */
    Optional<Preview> find(String targetType, long targetId) {
        if (MEDIA.equals(targetType)) {
            return albumService.findMedia(targetId).map(photo -> new Preview(photo.url(), photo.mediaType()));
        }
        return Optional.empty();
    }
}
