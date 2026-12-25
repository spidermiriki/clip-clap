package be.heh.clipclap.reputation.internal;

/** L'avis de cette réservation a été supprimé par l'administrateur (#48) : on ne peut pas en laisser un autre. */
class ReviewRemovedByModerationException extends RuntimeException {

    ReviewRemovedByModerationException(long bookingId) {
        super("L'avis de la réservation " + bookingId + " a été supprimé par la modération : un nouvel avis n'est pas possible.");
    }
}
