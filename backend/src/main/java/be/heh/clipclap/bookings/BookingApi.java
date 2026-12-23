package be.heh.clipclap.bookings;

import java.util.Map;

/**
 * API publique du module bookings, utilisable par les autres modules.
 */
public interface BookingApi {

    /**
     * Nombre de réservations par statut (#52, statistiques du back-office). Une réservation
     * multiple (pack) compte une réservation par créneau : le statut est porté par chaque créneau.
     *
     * @return une entrée pour chacun des six statuts, dans l'ordre du cycle de vie, 0 si aucune réservation
     */
    Map<String, Long> countByStatus();
}
