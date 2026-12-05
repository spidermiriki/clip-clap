package be.heh.clipclap.bookings.internal;

/** Terminer (#37) : le créneau doit avoir commencé avant de pouvoir clôturer la prestation. */
class BookingNotStartedException extends RuntimeException {
    BookingNotStartedException(long bookingId) {
        super("Prestation pas encore commencée : " + bookingId);
    }
}
