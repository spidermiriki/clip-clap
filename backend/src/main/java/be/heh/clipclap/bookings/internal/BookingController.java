package be.heh.clipclap.bookings.internal;

import be.heh.clipclap.bookings.Booking;
import be.heh.clipclap.bookings.BookingDetail;
import be.heh.clipclap.bookings.BookingView;
import be.heh.clipclap.bookings.CreatorBookings;
import be.heh.clipclap.users.UserApi;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static org.springframework.http.HttpStatus.CREATED;

@RestController
@RequestMapping("/api/bookings")
class BookingController {

    private final BookingServiceImpl bookingService;
    private final UserApi userApi;

    BookingController(BookingServiceImpl bookingService, UserApi userApi) {
        this.bookingService = bookingService;
        this.userApi = userApi;
    }

    @PostMapping
    @ResponseStatus(CREATED)
    Booking creer(Authentication auth, @RequestBody BookingCommand command) {
        return bookingService.creer(userApi.requireCurrentUserId(auth), command);
    }

    /** Réservation multiple en pack (#41) : plusieurs créneaux de la même prestation, en une demande. */
    @PostMapping("/pack")
    @ResponseStatus(CREATED)
    List<Booking> creerPack(Authentication auth, @RequestBody BookingPackCommand command) {
        return bookingService.creerPack(userApi.requireCurrentUserId(auth), command);
    }

    @GetMapping("/{bookingId}")
    BookingDetail detail(Authentication auth, @PathVariable long bookingId) {
        return bookingService.detail(bookingId, userApi.requireCurrentUserId(auth));
    }

    /** Réservations reçues par le créateur connecté (#31), tableau de bord #32. */
    @GetMapping("/creator")
    CreatorBookings mine(Authentication auth) {
        return bookingService.listerPourCreateur(userApi.requireCurrentUserId(auth));
    }

    /** Réservations du client connecté (#34), page « Mes réservations ». */
    @GetMapping("/client")
    List<BookingView> mesReservations(Authentication auth) {
        return bookingService.listerPourClient(userApi.requireCurrentUserId(auth));
    }

    @PostMapping("/{bookingId}/accept")
    BookingView accept(Authentication auth, @PathVariable long bookingId) {
        return bookingService.accepter(bookingId, userApi.requireCurrentUserId(auth));
    }

    @PostMapping("/{bookingId}/refuse")
    BookingView refuse(Authentication auth, @PathVariable long bookingId,
                       @RequestBody(required = false) RefuseCommand command) {
        return bookingService.refuser(bookingId, userApi.requireCurrentUserId(auth), command);
    }

    /** Annuler (#35) : par le client concerné, gratuite dès 48 h avant le créneau, sinon tardive. */
    @PostMapping("/{bookingId}/cancel")
    BookingView cancel(Authentication auth, @PathVariable long bookingId) {
        return bookingService.annuler(bookingId, userApi.requireCurrentUserId(auth));
    }

    /** Terminer (#37) : par le créateur concerné, bouton du tableau de bord (#38). */
    @PostMapping("/{bookingId}/complete")
    BookingView complete(Authentication auth, @PathVariable long bookingId) {
        return bookingService.terminer(bookingId, userApi.requireCurrentUserId(auth));
    }
}
