package be.heh.clipclap.reputation;

/**
 * Chiffres globaux de reputation pour l'accueil (#163). Une valeur vaut {@code null} tant qu'il n'y a
 * aucune donnée pour la calculer.
 *
 * @param completedBookings    prestations passées à Terminée, {@code null} s'il n'y en a aucune
 * @param averageRating        note moyenne de tous les avis, de 1 à 5
 * @param averageResponseHours délai moyen entre une demande et la confirmation ou le refus du créateur,
 *                             en heures
 */
public record GlobalStats(Long completedBookings, Double averageRating, Double averageResponseHours) {}
