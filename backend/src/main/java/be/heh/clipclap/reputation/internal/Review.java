package be.heh.clipclap.reputation.internal;

import java.time.Instant;

/** Avis tel que son auteur le voit (#45) : avec la réservation et le créateur concernés. */
record Review(long id, long bookingId, long creatorId, int rating, String comment, Instant createdAt,
              Instant updatedAt) {}
