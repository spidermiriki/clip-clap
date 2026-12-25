package be.heh.clipclap.reputation.internal;

import be.heh.clipclap.bookings.BookingStatusChanged;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Set;

/**
 * Délai de réponse des créateurs (#163) : note la demande à la création de la réservation, puis la
 * réponse quand le créateur la confirme ou la refuse. Une expiration ou une annulation par le client
 * n'est pas une réponse. Même principe que {@link BookingCompletionListener} : après le commit, dans
 * sa propre transaction.
 */
@Component
class BookingResponseListener {

    private static final Set<String> REPONSES = Set.of("CONFIRMEE", "REFUSEE");

    private final BookingResponseRepository responses;

    BookingResponseListener(BookingResponseRepository responses) {
        this.responses = responses;
    }

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    void onStatusChanged(BookingStatusChanged event) {
        if (event.previousStatus() == null && "EN_ATTENTE".equals(event.newStatus())) {
            responses.insertRequest(event.bookingId(), event.creatorId(), event.occurredAt());
        } else if ("EN_ATTENTE".equals(event.previousStatus()) && REPONSES.contains(event.newStatus())) {
            responses.recordResponse(event.bookingId(), event.occurredAt());
        }
    }
}
