package be.heh.clipclap.reputation.internal;

import be.heh.clipclap.reputation.CreatorReviews;
import be.heh.clipclap.reputation.CreatorReviews.PublicReview;
import be.heh.clipclap.reputation.GlobalStats;
import be.heh.clipclap.reputation.ReputationApi;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Avis et notes (#45) : un avis (note de 1 à 5 et texte) par prestation terminée, déposé par son
 * client dans les 30 jours qui suivent le passage à Terminée, puis modifiable ou supprimable par
 * lui seul, sans limite de temps.
 */
@Service
class ReviewService implements ReputationApi {

    static final Duration DELAI_AVIS = Duration.ofDays(30);
    static final int LONGUEUR_MAX = 1000;

    private final ReviewRepository reviews;
    private final BookingResponseRepository responses;
    private final BadgeRepository badges;
    private final Clock clock;

    // @Qualifier : offeringsClock est @Primary et l'emporterait sur le nom du paramètre
    ReviewService(ReviewRepository reviews, BookingResponseRepository responses, BadgeRepository badges,
            @Qualifier("reputationClock") Clock reputationClock) {
        this.reviews = reviews;
        this.responses = responses;
        this.badges = badges;
        this.clock = reputationClock;
    }

    /** Appelé par {@link BookingCompletionListener} quand une réservation passe à Terminée. */
    @Transactional
    void ouvrirAvis(long bookingId, long clientId, long creatorId, Instant completedAt) {
        reviews.insertReviewable(bookingId, clientId, creatorId, completedAt);
    }

    @Transactional
    Review creer(long clientId, ReviewCommand command) {
        if (command == null || command.bookingId() == null) {
            throw new IllegalArgumentException("La réservation est obligatoire");
        }
        long bookingId = command.bookingId();
        int rating = validerNote(command.rating());
        String comment = validerTexte(command.comment());

        Instant completedAt = reviews.findCompletedAt(bookingId, clientId)
                .orElseThrow(() -> new ReviewNotAllowedException(bookingId));
        if (reviews.existsForBooking(bookingId)) {
            throw new ReviewAlreadyExistsException(bookingId);
        }
        if (reviews.isModerated(bookingId)) {
            throw new ReviewRemovedByModerationException(bookingId);
        }
        if (clock.instant().isAfter(completedAt.plus(DELAI_AVIS))) {
            throw new ReviewPeriodExpiredException(bookingId);
        }
        try {
            return reviews.create(bookingId, rating, comment);
        } catch (DuplicateKeyException e) {
            // Deux envois simultanés : la clé unique sur booking_id ne garde que le premier.
            throw new ReviewAlreadyExistsException(bookingId);
        }
    }

    @Transactional
    Review modifier(long clientId, long reviewId, ReviewCommand command) {
        if (command == null) {
            throw new IllegalArgumentException("La note et le texte sont obligatoires");
        }
        int rating = validerNote(command.rating());
        String comment = validerTexte(command.comment());
        if (!reviews.update(reviewId, clientId, rating, comment, clock.instant())) {
            throw new ReviewNotFoundException(reviewId);
        }
        return reviews.findById(reviewId).orElseThrow(() -> new ReviewNotFoundException(reviewId));
    }

    @Transactional
    void supprimer(long clientId, long reviewId) {
        if (!reviews.delete(reviewId, clientId)) {
            throw new ReviewNotFoundException(reviewId);
        }
    }

    @Transactional(readOnly = true)
    MyReviews mesAvis(long clientId) {
        Instant limite = clock.instant().minus(DELAI_AVIS);
        return new MyReviews(reviews.findByClient(clientId),
                reviews.findReviewableWithoutReview(clientId, limite, DELAI_AVIS));
    }

    @Override
    @Transactional(readOnly = true)
    public CreatorReviews findCreatorReviews(long creatorId) {
        List<PublicReview> liste = reviews.findPublicByCreator(creatorId);
        Double moyenne = liste.isEmpty()
                ? null
                : liste.stream().mapToInt(PublicReview::rating).average().orElseThrow();
        return new CreatorReviews(moyenne, liste.size(), liste);
    }

    /**
     * Avis reçus et délai moyen de réponse du créateur connecté (#179). Le délai vient de la même
     * requête que le badge « Réponse rapide » : les deux chiffres concordent toujours.
     */
    @Transactional(readOnly = true)
    ReceivedReviews avisRecus(long creatorId) {
        CreatorReviews avis = findCreatorReviews(creatorId);
        return new ReceivedReviews(avis.averageRating(), avis.count(), badges.averageResponseHours(creatorId),
                avis.reviews());
    }

    @Override
    @Transactional(readOnly = true)
    public GlobalStats findGlobalStats(Set<Long> excludedCreatorIds) {
        long terminees = reviews.countCompleted();
        return new GlobalStats(terminees == 0 ? null : terminees, reviews.averageRating(excludedCreatorIds),
                responses.averageResponseHours(excludedCreatorIds));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PublicReview> findReview(long reviewId) {
        return reviews.findById(reviewId).map(review -> new PublicReview(review.id(), review.rating(),
                review.comment(), review.createdAt(), review.updatedAt()));
    }

    @Override
    @Transactional
    public void deleteReviewByModeration(long reviewId) {
        reviews.deleteByModeration(reviewId, clock.instant());
    }

    private static int validerNote(Integer rating) {
        if (rating == null || rating < 1 || rating > 5) {
            throw new IllegalArgumentException("La note doit être comprise entre 1 et 5");
        }
        return rating;
    }

    private static String validerTexte(String comment) {
        String texte = comment == null ? "" : comment.strip();
        if (texte.isEmpty()) {
            throw new IllegalArgumentException("Le texte de l'avis est obligatoire");
        }
        if (texte.length() > LONGUEUR_MAX) {
            throw new IllegalArgumentException("Le texte de l'avis ne doit pas dépasser " + LONGUEUR_MAX + " caractères");
        }
        return texte;
    }
}
