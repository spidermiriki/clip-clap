package be.heh.clipclap.reputation;

/**
 * Badges automatiques d'un créateur (#51), recalculés à chaque lecture.
 */
public enum Badge {

    /** Moins de 3 prestations terminées. */
    NOUVEAU,

    /** Note moyenne d'au moins 4,5 sur au moins 10 avis. */
    TOP_CREATEUR,

    /** Délai moyen de réponse aux demandes inférieur à 24 h. */
    REPONSE_RAPIDE
}
