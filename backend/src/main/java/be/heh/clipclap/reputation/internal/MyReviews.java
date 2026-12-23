package be.heh.clipclap.reputation.internal;

import java.util.List;

/**
 * Avis du client connecté (#45) et réservations qu'il peut encore évaluer : terminées, sans avis,
 * dans le délai de 30 jours.
 */
record MyReviews(List<Review> reviews, List<ReviewableBooking> reviewable) {}
