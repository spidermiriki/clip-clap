package be.heh.clipclap.reputation.internal;

/** Corps de création ({@code bookingId} obligatoire) ou de modification ({@code bookingId} ignoré) d'un avis (#45). */
record ReviewCommand(Long bookingId, Integer rating, String comment) {}
