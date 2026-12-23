package be.heh.clipclap.reputation.internal;

import be.heh.clipclap.bookings.BookingStatusChanged;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Ouvre l'avis d'une prestation quand elle passe à Terminée (#45). reputation n'interroge pas
 * bookings : il garde lui-même les réservations terminées, avec leur date de fin.
 * <p>
 * Équivalent de {@code @ApplicationModuleListener} sans le module d'événements de Spring Modulith,
 * absent du projet : appelé après le commit du passage à Terminée, dans sa propre transaction, si
 * bien qu'une erreur ici n'annule jamais la clôture de la prestation.
 */
@Component
class BookingCompletionListener {

    private final ReviewService reviewService;

    BookingCompletionListener(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    void onStatusChanged(BookingStatusChanged event) {
        if ("TERMINEE".equals(event.newStatus())) {
            reviewService.ouvrirAvis(event.bookingId(), event.clientId(), event.creatorId(), event.occurredAt());
        }
    }
}
