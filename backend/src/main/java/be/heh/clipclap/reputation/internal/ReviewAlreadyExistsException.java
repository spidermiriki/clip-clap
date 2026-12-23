package be.heh.clipclap.reputation.internal;

/** Un avis existe déjà pour cette réservation (#45, scénario 30). */
class ReviewAlreadyExistsException extends RuntimeException {

    ReviewAlreadyExistsException(long bookingId) {
        super("Un avis a déjà été laissé pour la réservation " + bookingId + ".");
    }
}
