package be.heh.clipclap.bookings.internal;

import be.heh.clipclap.bookings.BookingApi;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
class BookingApiImpl implements BookingApi {

    private final BookingRepository bookings;

    BookingApiImpl(BookingRepository bookings) {
        this.bookings = bookings;
    }

    @Override
    public Map<String, Long> countByStatus() {
        Map<String, Long> parStatut = bookings.countByStatus();
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String statut : BookingServiceImpl.STATUTS) {
            counts.put(statut, parStatut.getOrDefault(statut, 0L));
        }
        return counts;
    }
}
