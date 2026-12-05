package be.heh.clipclap.bookings.internal;

import be.heh.clipclap.TestcontainersConfiguration;
import be.heh.clipclap.bookings.Booking;
import be.heh.clipclap.bookings.BookingDetail;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Expiration automatique des demandes non traitées (#36, scénario 19). Horloge figée (même
 * technique que {@code offeringsClock}, #28) pour tester les frontières autour de 7 jours sans
 * attendre en temps réel.
 */
@SpringBootTest
@Transactional
@Import(TestcontainersConfiguration.class)
class BookingExpirationTest {

    static final Clock HORLOGE = Clock.fixed(Instant.parse("2027-06-15T12:00:00Z"), ZoneOffset.UTC);
    static final Duration SEPT_JOURS = Duration.ofDays(7);

    @TestBean(name = "bookingsClock") Clock bookingsClock;
    @Autowired BookingServiceImpl service;
    @Autowired JdbcClient jdbc;

    static Clock bookingsClock() {
        return HORLOGE;
    }

    @Test
    void expirerLesDemandesNonTraitees_moinsDe7Jours_neLesTouchePas() {
        long client = insertUser("client@expiration.test", "sub-client-exp1", "CLIENT");
        long creator = insertCreator("creator@expiration.test", "sub-creator-exp1");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));
        setCreatedAt(booking.id(), SEPT_JOURS.minusHours(1));

        int expirees = service.expirerLesDemandesNonTraitees();

        assertThat(expirees).isZero();
        assertThat(detailStatus(booking.id(), client)).isEqualTo("EN_ATTENTE");
    }

    /**
     * Pile 7 jours expire déjà (le critère d'acceptation dit « après 7 jours » ; à l'instant T + 7
     * jours exactement, le délai est écoulé, pas « presque écoulé »).
     */
    @Test
    void expirerLesDemandesNonTraitees_exactement7Jours_expire() {
        long client = insertUser("client@expiration.test", "sub-client-exp2", "CLIENT");
        long creator = insertCreator("creator@expiration.test", "sub-creator-exp2");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));
        setCreatedAt(booking.id(), SEPT_JOURS);

        int expirees = service.expirerLesDemandesNonTraitees();

        assertThat(expirees).isEqualTo(1);
        assertThat(detailStatus(booking.id(), client)).isEqualTo("EXPIREE");
    }

    @Test
    void expirerLesDemandesNonTraitees_plusDe7Jours_expire() {
        long client = insertUser("client@expiration.test", "sub-client-exp3", "CLIENT");
        long creator = insertCreator("creator@expiration.test", "sub-creator-exp3");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));
        setCreatedAt(booking.id(), SEPT_JOURS.plusDays(3));

        int expirees = service.expirerLesDemandesNonTraitees();

        assertThat(expirees).isEqualTo(1);
        assertThat(detailStatus(booking.id(), client)).isEqualTo("EXPIREE");
    }

    @Test
    void expirerLesDemandesNonTraitees_enregistreUneEntreeDHistoriqueSansActeur() {
        long client = insertUser("client@expiration.test", "sub-client-exp4", "CLIENT");
        long creator = insertCreator("creator@expiration.test", "sub-creator-exp4");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));
        setCreatedAt(booking.id(), SEPT_JOURS.plusDays(1));

        service.expirerLesDemandesNonTraitees();

        var historique = service.detail(booking.id(), client).historique();
        assertThat(historique).hasSize(2);
        var expiration = historique.get(1);
        assertThat(expiration.previousStatus()).isEqualTo("EN_ATTENTE");
        assertThat(expiration.newStatus()).isEqualTo("EXPIREE");
        assertThat(expiration.actorId()).isNull();
    }

    /**
     * Une demande déjà confirmée par le créateur avant le passage planifié doit garder sa
     * décision : l'expiration ne porte que sur les demandes encore En attente.
     */
    @Test
    void expirerLesDemandesNonTraitees_uneDemandeDejaConfirmee_preserveLaDecisionDuCreateur() {
        long client = insertUser("client@expiration.test", "sub-client-exp5", "CLIENT");
        long creator = insertCreator("creator@expiration.test", "sub-creator-exp5");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));
        setCreatedAt(booking.id(), SEPT_JOURS.plusDays(3));
        service.changerStatut(booking.id(), creator, "CONFIRMEE");

        int expirees = service.expirerLesDemandesNonTraitees();

        assertThat(expirees).isZero();
        assertThat(detailStatus(booking.id(), client)).isEqualTo("CONFIRMEE");
        assertThat(service.detail(booking.id(), client).historique()).hasSize(2);
    }

    @Test
    void expirerLesDemandesNonTraitees_appelRepete_estSansEffetSurUneDemandeDejaExpiree() {
        long client = insertUser("client@expiration.test", "sub-client-exp6", "CLIENT");
        long creator = insertCreator("creator@expiration.test", "sub-creator-exp6");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));
        setCreatedAt(booking.id(), SEPT_JOURS.plusDays(1));
        assertThat(service.expirerLesDemandesNonTraitees()).isEqualTo(1);

        int secondPassage = service.expirerLesDemandesNonTraitees();

        assertThat(secondPassage).isZero();
        assertThat(detailStatus(booking.id(), client)).isEqualTo("EXPIREE");
        assertThat(service.detail(booking.id(), client).historique()).hasSize(2);
    }

    /**
     * Revue de #144 reprise sur #150 : « accepter une demande dont le créneau est déjà passé
     * reste possible » — une demande dont le créneau a déjà commencé expire désormais même avant
     * {@link #SEPT_JOURS}.
     */
    @Test
    void expirerLesDemandesNonTraitees_creneauDejaCommence_expireAvant7Jours() {
        long client = insertUser("client@expiration.test", "sub-client-exp8", "CLIENT");
        long creator = insertCreator("creator@expiration.test", "sub-creator-exp8");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));
        setCreatedAt(booking.id(), Duration.ofHours(1));
        demarrerLeCreneau(slot, HORLOGE.instant().minusSeconds(1));

        int expirees = service.expirerLesDemandesNonTraitees();

        assertThat(expirees).isEqualTo(1);
        assertThat(detailStatus(booking.id(), client)).isEqualTo("EXPIREE");
    }

    @Test
    void expirerLesDemandesNonTraitees_creneauPasEncoreCommence_neLaTouchePas() {
        long client = insertUser("client@expiration.test", "sub-client-exp9", "CLIENT");
        long creator = insertCreator("creator@expiration.test", "sub-creator-exp9");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));
        setCreatedAt(booking.id(), Duration.ofHours(1));
        demarrerLeCreneau(slot, HORLOGE.instant().plusSeconds(1));

        int expirees = service.expirerLesDemandesNonTraitees();

        assertThat(expirees).isZero();
        assertThat(detailStatus(booking.id(), client)).isEqualTo("EN_ATTENTE");
    }

    @Test
    void expirerLesDemandesNonTraitees_libereLeCreneauPourUneNouvelleReservation() {
        long premierClient = insertUser("premier@expiration.test", "sub-premier-exp7", "CLIENT");
        long secondClient = insertUser("second@expiration.test", "sub-second-exp7", "CLIENT");
        long creator = insertCreator("creator@expiration.test", "sub-creator-exp7");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        Booking premiere = service.creer(premierClient, new BookingCommand(offering, slot, Set.of()));
        setCreatedAt(premiere.id(), SEPT_JOURS.plusDays(1));
        service.expirerLesDemandesNonTraitees();

        Booking seconde = service.creer(secondClient, new BookingCommand(offering, slot, Set.of()));

        assertThat(seconde.status()).isEqualTo("EN_ATTENTE");
    }

    private String detailStatus(long bookingId, long requesterId) {
        BookingDetail detail = service.detail(bookingId, requesterId);
        return detail.booking().status();
    }

    /** Recule {@code created_at} de {@code anciennete} avant l'horloge figée du test. */
    private void setCreatedAt(long bookingId, Duration anciennete) {
        jdbc.sql("UPDATE bookings SET created_at = :t WHERE id = :id")
                .param("t", OffsetDateTime.ofInstant(HORLOGE.instant().minus(anciennete), ZoneOffset.UTC))
                .param("id", bookingId)
                .update();
    }

    /** Déplace un créneau pour qu'il commence à {@code debut} (durée d'une heure conservée). */
    private void demarrerLeCreneau(long slotId, Instant debut) {
        jdbc.sql("UPDATE availability_slots SET starts_at = :d, ends_at = :f WHERE id = :id")
                .param("d", OffsetDateTime.ofInstant(debut, ZoneOffset.UTC))
                .param("f", OffsetDateTime.ofInstant(debut.plus(Duration.ofHours(1)), ZoneOffset.UTC))
                .param("id", slotId)
                .update();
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

    private long insertSlot(long creatorId, String startsAt, String endsAt) {
        return jdbc.sql("""
                INSERT INTO availability_slots (creator_id, starts_at, ends_at)
                VALUES (:c, :d, :f) RETURNING id
                """)
                .param("c", creatorId)
                .param("d", OffsetDateTime.parse(startsAt))
                .param("f", OffsetDateTime.parse(endsAt))
                .query(Long.class).single();
    }
}
