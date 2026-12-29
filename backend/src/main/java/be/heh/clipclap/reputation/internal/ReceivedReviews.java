package be.heh.clipclap.reputation.internal;

import be.heh.clipclap.reputation.CreatorReviews.PublicReview;

import java.util.List;

/**
 * Réputation du créateur connecté, affichée sur son tableau de bord (#179) : ses avis, comme sur son
 * profil public (sans donnée du client), et son délai moyen de réponse aux demandes.
 *
 * @param averageRating        note moyenne de 1 à 5, {@code null} sans avis
 * @param averageResponseHours délai moyen de réponse en heures, même mesure que l'accueil et le badge
 *                             « Réponse rapide » ; {@code null} sans demande confirmée ou refusée
 */
record ReceivedReviews(Double averageRating, int count, Double averageResponseHours, List<PublicReview> reviews) {}
