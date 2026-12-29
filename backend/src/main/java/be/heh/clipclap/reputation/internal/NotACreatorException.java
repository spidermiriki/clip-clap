package be.heh.clipclap.reputation.internal;

/** Les avis reçus et le délai de réponse ne concernent que les créateurs (#179). */
class NotACreatorException extends RuntimeException {

    NotACreatorException() {
        super("Les avis reçus sont réservés aux comptes créateur.");
    }
}
