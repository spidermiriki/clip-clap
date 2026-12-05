package be.heh.clipclap.bookings.internal;

/** Annuler (#35, revue de #149) : le créneau a déjà commencé, l'annulation n'a plus de sens. */
class BookingAlreadyStartedException extends RuntimeException {
    BookingAlreadyStartedException(long bookingId) {
        super("Créneau déjà commencé : " + bookingId);
    }
}
