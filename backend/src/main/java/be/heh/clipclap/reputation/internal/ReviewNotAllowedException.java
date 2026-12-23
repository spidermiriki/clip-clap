package be.heh.clipclap.reputation.internal;

/** La réservation n'est pas une prestation terminée du client connecté (#45, scénario 29). */
class ReviewNotAllowedException extends RuntimeException {

    ReviewNotAllowedException(long bookingId) {
        super("Aucune prestation terminée ne permet de laisser un avis sur la réservation " + bookingId + ".");
    }
}
