package be.heh.clipclap.reputation.internal;

/** Plus de 30 jours ont passé depuis la fin de la prestation (#45, scénario 31). */
class ReviewPeriodExpiredException extends RuntimeException {

    ReviewPeriodExpiredException(long bookingId) {
        super("Le délai de 30 jours pour laisser un avis sur la réservation " + bookingId + " est dépassé.");
    }
}
