package be.heh.clipclap.catalog;

/**
 * Chiffres clés de la page d'accueil (#76), agrégés par catalog depuis les API publiques des
 * autres modules. Une valeur vaut {@code null} tant qu'il n'y a aucune donnée pour la calculer.
 *
 * @param activeCreators       créateurs validés et non suspendus (ceux de la galerie)
 * @param completedBookings    prestations au statut Terminée
 * @param averageRating        note moyenne de tous les avis, de 1 à 5
 * @param averageResponseHours délai moyen de réponse des créateurs aux demandes, en heures
 */
public record CatalogStats(long activeCreators, Long completedBookings, Double averageRating,
		Double averageResponseHours) {}
