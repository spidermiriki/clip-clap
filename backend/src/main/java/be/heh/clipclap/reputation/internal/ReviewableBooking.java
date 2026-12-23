package be.heh.clipclap.reputation.internal;

import java.time.Instant;

/**
 * Réservation terminée qui ouvre droit à un avis (#45).
 *
 * @param reviewDeadline fin du délai de 30 jours après {@code completedAt}
 */
record ReviewableBooking(long bookingId, long clientId, long creatorId, Instant completedAt, Instant reviewDeadline) {}
