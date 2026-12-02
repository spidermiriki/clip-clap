package be.heh.clipclap.bookings.internal;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Expiration automatique des demandes non traitées (#36, scénario 19). */
@Component
class BookingExpirationScheduler {

    private final BookingServiceImpl bookingService;

    BookingExpirationScheduler(BookingServiceImpl bookingService) {
        this.bookingService = bookingService;
    }

    /** Toutes les heures : largement assez fréquent pour un délai de 7 jours. */
    @Scheduled(cron = "0 0 * * * *")
    void expirerLesDemandesNonTraitees() {
        bookingService.expirerLesDemandesNonTraitees();
    }
}
