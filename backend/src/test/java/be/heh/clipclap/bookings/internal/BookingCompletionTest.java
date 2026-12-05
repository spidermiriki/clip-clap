package be.heh.clipclap.bookings.internal;

import be.heh.clipclap.TestcontainersConfiguration;
import be.heh.clipclap.bookings.BookingStatusChanged;
import be.heh.clipclap.bookings.BookingView;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Marquer une prestation comme terminée (#37, scénario 20). Horloge figée (même technique que
 * {@code offeringsClock}, #28) pour tester la frontière à l'heure de début du créneau sans
 * attendre en temps réel.
 */
@SpringBootTest
@RecordApplicationEvents
@Transactional
@Import(TestcontainersConfiguration.class)
class BookingCompletionTest {

    static final Clock HORLOGE = Clock.fixed(Instant.parse("2027-08-20T15:00:00Z"), ZoneOffset.UTC);

    @TestBean(name = "bookingsClock") Clock bookingsClock;
    @Autowired BookingServiceImpl service;
    @Autowired JdbcClient jdbc;
    @Autowired ApplicationEvents events;

    static Clock bookingsClock() {
        return HORLOGE;
    }

    @Test
    void terminer_parLeCreateurConcerneApresLeDebutDuCreneau_passeATermineeEtExposeCompletedAt() {
        long creator = insertCreator("creator@completion.test", "sub-creator-comp1");
        long client = insertUser("client@completion.test", "sub-client-comp1", "CLIENT");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, HORLOGE.instant().minus(Duration.ofHours(1)), HORLOGE.instant());
        long bookingId = service.creer(client, new BookingCommand(offering, slot, Set.of())).id();
        service.changerStatut(bookingId, creator, "CONFIRMEE");
        assertThat(vueDuCreateur(bookingId, creator).completedAt()).isNull();

        BookingView vue = service.terminer(bookingId, creator);

        assertThat(vue.status()).isEqualTo("TERMINEE");
        assertThat(vue.completedAt()).isNotNull();
    }

    /** « À partir de » l'heure de début : pile à cette heure-là, la clôture est déjà autorisée. */
    @Test
    void terminer_exactementALHeureDeDebutDuCreneau_estAutorise() {
        long creator = insertCreator("creator@completion.test", "sub-creator-comp2");
        long client = insertUser("client@completion.test", "sub-client-comp2", "CLIENT");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, HORLOGE.instant(), HORLOGE.instant().plus(Duration.ofHours(1)));
        long bookingId = service.creer(client, new BookingCommand(offering, slot, Set.of())).id();
        service.changerStatut(bookingId, creator, "CONFIRMEE");

        BookingView vue = service.terminer(bookingId, creator);

        assertThat(vue.status()).isEqualTo("TERMINEE");
    }

    @Test
    void terminer_avantLeDebutDuCreneau_leveBookingNotStartedException() {
        long creator = insertCreator("creator@completion.test", "sub-creator-comp3");
        long client = insertUser("client@completion.test", "sub-client-comp3", "CLIENT");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, HORLOGE.instant().plus(Duration.ofMinutes(1)), HORLOGE.instant().plus(Duration.ofMinutes(61)));
        long bookingId = service.creer(client, new BookingCommand(offering, slot, Set.of())).id();
        service.changerStatut(bookingId, creator, "CONFIRMEE");

        assertThatThrownBy(() -> service.terminer(bookingId, creator))
                .isInstanceOf(BookingNotStartedException.class);

        BookingView vue = vueDuCreateur(bookingId, creator);
        assertThat(vue.status()).isEqualTo("CONFIRMEE");
        assertThat(vue.completedAt()).isNull();
    }

    @Test
    void terminer_reservationPasConfirmee_leveInvalidBookingTransitionException() {
        long creator = insertCreator("creator@completion.test", "sub-creator-comp4");
        long client = insertUser("client@completion.test", "sub-client-comp4", "CLIENT");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, HORLOGE.instant().minus(Duration.ofHours(1)), HORLOGE.instant());
        long bookingId = service.creer(client, new BookingCommand(offering, slot, Set.of())).id();

        assertThatThrownBy(() -> service.terminer(bookingId, creator))
                .isInstanceOf(InvalidBookingTransitionException.class);
    }

    @Test
    void terminer_parUnAutreCreateur_leveBookingAccessDeniedException() {
        long creator = insertCreator("creator@completion.test", "sub-creator-comp5");
        long unAutreCreateur = insertCreator("autre@completion.test", "sub-autre-comp5");
        long client = insertUser("client@completion.test", "sub-client-comp5", "CLIENT");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, HORLOGE.instant().minus(Duration.ofHours(1)), HORLOGE.instant());
        long bookingId = service.creer(client, new BookingCommand(offering, slot, Set.of())).id();
        service.changerStatut(bookingId, creator, "CONFIRMEE");

        assertThatThrownBy(() -> service.terminer(bookingId, unAutreCreateur))
                .isInstanceOf(BookingAccessDeniedException.class);
    }

    @Test
    void terminer_reservationInconnue_leveBookingNotFoundException() {
        assertThatThrownBy(() -> service.terminer(999_999L, 1L))
                .isInstanceOf(BookingNotFoundException.class);
    }

    @Test
    void terminer_enregistreUneEntreeDHistoriqueEtPublieLEvenement() {
        long creator = insertCreator("creator@completion.test", "sub-creator-comp6");
        long client = insertUser("client@completion.test", "sub-client-comp6", "CLIENT");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, HORLOGE.instant().minus(Duration.ofHours(1)), HORLOGE.instant());
        long bookingId = service.creer(client, new BookingCommand(offering, slot, Set.of())).id();
        service.changerStatut(bookingId, creator, "CONFIRMEE");

        service.terminer(bookingId, creator);

        var historique = service.detail(bookingId, client).historique();
        assertThat(historique).hasSize(3);
        var derniere = historique.get(2);
        assertThat(derniere.previousStatus()).isEqualTo("CONFIRMEE");
        assertThat(derniere.newStatus()).isEqualTo("TERMINEE");
        assertThat(derniere.actorId()).isEqualTo(creator);

        assertThat(events.stream(BookingStatusChanged.class))
                .anyMatch(e -> e.bookingId() == bookingId && e.newStatus().equals("TERMINEE")
                        && e.previousStatus().equals("CONFIRMEE") && e.actorId().equals(creator));
    }

    @Test
    void terminer_uneSecondeFois_neCreeAucuneNouvelleEntreeDHistoriqueNiNouvelEvenement() {
        long creator = insertCreator("creator@completion.test", "sub-creator-comp7");
        long client = insertUser("client@completion.test", "sub-client-comp7", "CLIENT");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, HORLOGE.instant().minus(Duration.ofHours(1)), HORLOGE.instant());
        long bookingId = service.creer(client, new BookingCommand(offering, slot, Set.of())).id();
        service.changerStatut(bookingId, creator, "CONFIRMEE");
        service.terminer(bookingId, creator);
        int historiqueApresLaPremiereClôture = service.detail(bookingId, client).historique().size();
        long evenementsApresLaPremiereClôture = events.stream(BookingStatusChanged.class).count();

        assertThatThrownBy(() -> service.terminer(bookingId, creator))
                .isInstanceOf(InvalidBookingTransitionException.class);

        assertThat(service.detail(bookingId, client).historique()).hasSize(historiqueApresLaPremiereClôture);
        assertThat(events.stream(BookingStatusChanged.class).count()).isEqualTo(evenementsApresLaPremiereClôture);
    }

    /**
     * {@code detail()} renvoie un {@code Booking} brut, sans les champs enrichis (dont
     * {@code completedAt}) : passer par {@code listerPourCreateur}, qui réutilise {@code toView}.
     */
    private BookingView vueDuCreateur(long bookingId, long creatorId) {
        return service.listerPourCreateur(creatorId).bookings().stream()
                .filter(v -> v.id() == bookingId)
                .findFirst()
                .orElseThrow();
    }

    private long insertUser(String email, String sub, String role) {
        return jdbc.sql("INSERT INTO users (email, sub, role) VALUES (:email, :sub, :role) RETURNING id")
                .param("email", email).param("sub", sub).param("role", role)
                .query(Long.class).single();
    }

    private long insertCreator(String email, String sub) {
        long id = insertUser(email, sub, "CREATOR");
        jdbc.sql("INSERT INTO creator_profiles (user_id, display_name, validation_status) VALUES (:id, :n, 'VALIDATED')")
                .param("id", id).param("n", email)
                .update();
        return id;
    }

    private long insertOffering(long creatorId, int durationMinutes, String basePrice) {
        return jdbc.sql("""
                INSERT INTO offerings (creator_id, name, duration_minutes, base_price)
                VALUES (:c, 'Prestation', :d, :p) RETURNING id
                """)
                .param("c", creatorId).param("d", durationMinutes).param("p", new BigDecimal(basePrice))
                .query(Long.class).single();
    }

    private long insertSlot(long creatorId, Instant startsAt, Instant endsAt) {
        return jdbc.sql("""
                INSERT INTO availability_slots (creator_id, starts_at, ends_at)
                VALUES (:c, :d, :f) RETURNING id
                """)
                .param("c", creatorId)
                .param("d", OffsetDateTime.ofInstant(startsAt, ZoneOffset.UTC))
                .param("f", OffsetDateTime.ofInstant(endsAt, ZoneOffset.UTC))
                .query(Long.class).single();
    }
}
