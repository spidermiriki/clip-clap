package be.heh.clipclap.reputation.internal;

/** Avis inexistant, ou écrit par un autre client (#45) : les deux cas répondent 404. */
class ReviewNotFoundException extends RuntimeException {

    ReviewNotFoundException(long reviewId) {
        super("Avis " + reviewId + " introuvable.");
    }
}
