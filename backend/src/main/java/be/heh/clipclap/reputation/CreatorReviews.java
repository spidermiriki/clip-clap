package be.heh.clipclap.reputation;

import java.time.Instant;
import java.util.List;

/**
 * Avis d'un créateur tels qu'affichés sur son profil public (#45). Aucune donnée personnelle du
 * client n'est exposée : un avis public ne porte que la note, le texte et ses dates.
 *
 * @param averageRating note moyenne de 1 à 5, {@code null} sans avis
 */
public record CreatorReviews(Double averageRating, int count, List<PublicReview> reviews) {

    public record PublicReview(long id, int rating, String comment, Instant createdAt, Instant updatedAt) {}
}
