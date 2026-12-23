package be.heh.clipclap.bookings.internal;

import be.heh.clipclap.TestcontainersConfiguration;
import be.heh.clipclap.bookings.Booking;
import be.heh.clipclap.bookings.BookingDetail;
import be.heh.clipclap.bookings.BookingStatusChanged;
import be.heh.clipclap.bookings.BookingView;
import be.heh.clipclap.bookings.CreatorBookings;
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
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@RecordApplicationEvents
@Transactional
@Import(TestcontainersConfiguration.class)
class BookingServiceImplTest {

    /**
     * Horloge figée (#150, revue de #149) : rend le seuil des 48 h de l'annulation (#35) testable
     * à l'exacte seconde, sans la marge réelle qu'il fallait auparavant absorber.
     */
    static final Clock HORLOGE = Clock.fixed(Instant.parse("2027-07-10T10:00:00Z"), ZoneOffset.UTC);

    @TestBean(name = "bookingsClock") Clock bookingsClock;

    static Clock bookingsClock() {
        return HORLOGE;
    }

    @Autowired
    BookingServiceImpl service;

    @Autowired
    JdbcClient jdbc;

    @Test
    void creer_prestationEtCreneauValides_inscritLaReservationEnAttenteAvecLeTotalEtSaPremiereEntreeDHistorique() {
        long client = insertUser("client@bookings.test", "sub-client-1", "CLIENT");
        long creator = insertCreator("creator@bookings.test", "sub-creator-1");
        long offering = insertOffering(creator, 60, "100.00");
        long option = insertOption(offering, "20.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");

        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of(option)));

        assertThat(booking.status()).isEqualTo("EN_ATTENTE");
        assertThat(booking.clientId()).isEqualTo(client);
        assertThat(booking.creatorId()).isEqualTo(creator);
        assertThat(booking.offeringId()).isEqualTo(offering);
        assertThat(booking.slotId()).isEqualTo(slot);
        assertThat(booking.totalPrice()).isEqualByComparingTo(new BigDecimal("120.00"));

        BookingDetail detail = service.detail(booking.id(), client);
        assertThat(detail.historique()).hasSize(1);
        assertThat(detail.historique().get(0).actorId()).isEqualTo(client);
        assertThat(detail.historique().get(0).previousStatus()).isNull();
        assertThat(detail.historique().get(0).newStatus()).isEqualTo("EN_ATTENTE");
    }

    @Test
    void creer_createurReserveSaProprePrestation_leveSelfBookingException() {
        long creator = insertCreator("createur@bookings.test", "sub-creator-2");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");

        assertThatThrownBy(() -> service.creer(creator, new BookingCommand(offering, slot, Set.of())))
                .isInstanceOf(SelfBookingException.class);
    }

    @Test
    void creer_creneauTropCourtPourLaPrestation_leveSlotNotBookableException() {
        long client = insertUser("client@bookings.test", "sub-client-3", "CLIENT");
        long creator = insertCreator("creator@bookings.test", "sub-creator-3");
        long offering = insertOffering(creator, 90, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T09:30+00:00");

        assertThatThrownBy(() -> service.creer(client, new BookingCommand(offering, slot, Set.of())))
                .isInstanceOf(SlotNotBookableException.class);
    }

    @Test
    void creer_creneauDejaReserveParUnAutreClient_leveSlotNotBookableException() {
        long creator = insertCreator("creator@bookings.test", "sub-creator-3b");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        long premierClient = insertUser("premier@bookings.test", "sub-premier-3b", "CLIENT");
        long secondClient = insertUser("second@bookings.test", "sub-second-3b", "CLIENT");
        service.creer(premierClient, new BookingCommand(offering, slot, Set.of()));

        // Depuis que findActivePeriods (#30, revue de #139) compte aussi EN_ATTENTE, isBookable()
        // refuse déjà ce même créneau de façon synchrone (occupé par la première demande) ; seule
        // une vraie course (deux INSERT concurrents, ni l'un ni l'autre encore visible par
        // isBookable au moment de leur propre lecture) exercerait uq_bookings_slot_active
        // elle-même — couvert séparément par BookingServiceImplConcurrenceTest, impossible à
        // provoquer de façon fiable ici avec une vraie base dans un test à une seule transaction.
        assertThatThrownBy(() -> service.creer(secondClient, new BookingCommand(offering, slot, Set.of())))
                .isInstanceOf(SlotNotBookableException.class);
    }

    @Test
    void creer_demandeEnAttenteSurUnCreneauVoisin_bloqueLeVoisinDansLaMarge() {
        // Revue de #139 : avant ce correctif, findActivePeriods (alors findConfirmedPeriods) ne
        // comptait que CONFIRMEE — une demande En attente seule ne faisait pas respecter la marge.
        long creator = insertCreator("creator@bookings.test", "sub-creator-marge");
        setSettings(creator, 0, 30);
        long offering = insertOffering(creator, 60, "100.00");
        long slotProche = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        // Commence 15 min après la fin du premier : à l'intérieur de la marge de 30 min
        long slotVoisin = insertSlot(creator, "2030-01-01T10:15+00:00", "2030-01-01T11:15+00:00");
        long premierClient = insertUser("premier@bookings.test", "sub-premier-marge", "CLIENT");
        long secondClient = insertUser("second@bookings.test", "sub-second-marge", "CLIENT");

        service.creer(premierClient, new BookingCommand(offering, slotProche, Set.of())); // EN_ATTENTE seulement

        assertThatThrownBy(() -> service.creer(secondClient, new BookingCommand(offering, slotVoisin, Set.of())))
                .isInstanceOf(SlotNotBookableException.class);
    }

    @Test
    void creer_creneauLibereApresRefus_permetUneNouvelleReservation() {
        long creator = insertCreator("creator@bookings.test", "sub-creator-3c");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        long premierClient = insertUser("premier@bookings.test", "sub-premier-3c", "CLIENT");
        long secondClient = insertUser("second@bookings.test", "sub-second-3c", "CLIENT");
        Booking premiere = service.creer(premierClient, new BookingCommand(offering, slot, Set.of()));
        service.changerStatut(premiere.id(), creator, "REFUSEE");

        Booking seconde = service.creer(secondClient, new BookingCommand(offering, slot, Set.of()));

        assertThat(seconde.status()).isEqualTo("EN_ATTENTE");
    }

    @Test
    void creer_prestationInconnue_leveOfferingNotFoundException() {
        long client = insertUser("client@bookings.test", "sub-client-4", "CLIENT");
        long creator = insertCreator("creator@bookings.test", "sub-creator-4");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");

        assertThatThrownBy(() -> service.creer(client, new BookingCommand(999_999L, slot, Set.of())))
                .isInstanceOf(OfferingNotFoundException.class);
    }

    @Test
    void creer_creneauInconnu_leveSlotNotFoundException() {
        long client = insertUser("client@bookings.test", "sub-client-5", "CLIENT");
        long creator = insertCreator("creator@bookings.test", "sub-creator-5");
        long offering = insertOffering(creator, 60, "100.00");

        assertThatThrownBy(() -> service.creer(client, new BookingCommand(offering, 999_999L, Set.of())))
                .isInstanceOf(SlotNotFoundException.class);
    }

    @Test
    void creer_offeringIdOuSlotIdManquant_leveIllegalArgumentException() {
        long client = insertUser("client@bookings.test", "sub-client-5b", "CLIENT");
        long creator = insertCreator("creator@bookings.test", "sub-creator-5b");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");

        assertThatThrownBy(() -> service.creer(client, new BookingCommand(null, slot, Set.of())))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.creer(client, new BookingCommand(offering, null, Set.of())))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void creer_optionInconnuePourLaPrestation_leveIllegalArgumentException() {
        long client = insertUser("client@bookings.test", "sub-client-6", "CLIENT");
        long creator = insertCreator("creator@bookings.test", "sub-creator-6");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");

        assertThatThrownBy(() -> service.creer(client, new BookingCommand(offering, slot, Set.of(999_999L))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ── Réservation multiple en pack (#41) ───────────────────────────────────

    @Test
    void creerPack_plusieursCreneauxValides_creeUnBookingParCreneauAvecLeMemePackId() {
        long client = insertUser("client@bookings.test", "sub-client-pack1", "CLIENT");
        long creator = insertCreator("creator@bookings.test", "sub-creator-pack1");
        long offering = insertOffering(creator, 60, "100.00");
        long option = insertOption(offering, "20.00");
        long slot1 = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        long slot2 = insertSlot(creator, "2030-01-02T09:00+00:00", "2030-01-02T10:00+00:00");

        List<Booking> pack = service.creerPack(client,
                new BookingPackCommand(offering, List.of(slot1, slot2), Set.of(option)));

        assertThat(pack).hasSize(2);
        assertThat(pack).allSatisfy(booking -> {
            assertThat(booking.status()).isEqualTo("EN_ATTENTE");
            assertThat(booking.clientId()).isEqualTo(client);
            // 120 € (options comprises) moins 5 % : pack de 2 créneaux (#43, scénario 25)
            assertThat(booking.totalPrice()).isEqualByComparingTo(new BigDecimal("114.00"));
            assertThat(booking.packId()).isNotNull().isEqualTo(pack.get(0).packId());
        });
        assertThat(pack).extracting(Booking::slotId).containsExactlyInAnyOrder(slot1, slot2);
    }

    @Test
    void creerPack_quatreCreneaux_enregistreLePrixAvecDixPourCentDeReduction() {
        long client = insertUser("client@bookings.test", "sub-client-pack9", "CLIENT");
        long creator = insertCreator("creator@bookings.test", "sub-creator-pack9");
        long offering = insertOffering(creator, 60, "100.00");
        List<Long> slots = List.of(
                insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00"),
                insertSlot(creator, "2030-01-02T09:00+00:00", "2030-01-02T10:00+00:00"),
                insertSlot(creator, "2030-01-03T09:00+00:00", "2030-01-03T10:00+00:00"),
                insertSlot(creator, "2030-01-04T09:00+00:00", "2030-01-04T10:00+00:00"));

        List<Booking> pack = service.creerPack(client, new BookingPackCommand(offering, slots, Set.of()));

        assertThat(pack).hasSize(4).allSatisfy(booking ->
                assertThat(booking.totalPrice()).isEqualByComparingTo(new BigDecimal("90.00")));
    }

    @Test
    void creerPack_unSeulCreneau_leveIllegalArgumentException() {
        long client = insertUser("client@bookings.test", "sub-client-pack2", "CLIENT");
        long creator = insertCreator("creator@bookings.test", "sub-creator-pack2");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");

        assertThatThrownBy(() -> service.creerPack(client, new BookingPackCommand(offering, List.of(slot), Set.of())))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void creerPack_unCreneauDejaPris_nAucunBookingDuPackNEstCreeToutOuRien() {
        long client = insertUser("client@bookings.test", "sub-client-pack3", "CLIENT");
        long autreClient = insertUser("autre@bookings.test", "sub-autre-pack3", "CLIENT");
        long creator = insertCreator("creator@bookings.test", "sub-creator-pack3");
        long offering = insertOffering(creator, 60, "100.00");
        long slotLibre = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        long slotDejaPris = insertSlot(creator, "2030-01-02T09:00+00:00", "2030-01-02T10:00+00:00");
        service.creer(autreClient, new BookingCommand(offering, slotDejaPris, Set.of()));

        assertThatThrownBy(() -> service.creerPack(client,
                new BookingPackCommand(offering, List.of(slotLibre, slotDejaPris), Set.of())))
                .isInstanceOf(SlotNotBookableException.class);

        assertThat(service.listerPourClient(client)).isEmpty();
    }

    @Test
    void creerPack_creneauxDuPackPlusProchesQueLaMarge_leveSlotNotBookableException() {
        long client = insertUser("client@bookings.test", "sub-client-pack6", "CLIENT");
        long creator = insertCreator("creator@bookings.test", "sub-creator-pack6");
        setSettings(creator, 0, 30);
        long offering = insertOffering(creator, 60, "100.00");
        long slot1 = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        long slot2 = insertSlot(creator, "2030-01-01T10:00+00:00", "2030-01-01T11:00+00:00");

        assertThatThrownBy(() -> service.creerPack(client,
                new BookingPackCommand(offering, List.of(slot1, slot2), Set.of())))
                .isInstanceOf(SlotNotBookableException.class);
    }

    @Test
    void creerPack_creneauxDuPackSeparesParLaMargeExacte_creeLePack() {
        long client = insertUser("client@bookings.test", "sub-client-pack7", "CLIENT");
        long creator = insertCreator("creator@bookings.test", "sub-creator-pack7");
        setSettings(creator, 0, 30);
        long offering = insertOffering(creator, 60, "100.00");
        long slot1 = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        long slot2 = insertSlot(creator, "2030-01-01T10:30+00:00", "2030-01-01T11:30+00:00");

        assertThat(service.creerPack(client, new BookingPackCommand(offering, List.of(slot1, slot2), Set.of())))
                .hasSize(2);
    }

    @Test
    void creerPack_creneauxDansLeDesordre_lesInsereParIdentifiantCroissant() {
        long client = insertUser("client@bookings.test", "sub-client-pack8", "CLIENT");
        long creator = insertCreator("creator@bookings.test", "sub-creator-pack8");
        long offering = insertOffering(creator, 60, "100.00");
        long slot1 = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        long slot2 = insertSlot(creator, "2030-01-02T09:00+00:00", "2030-01-02T10:00+00:00");

        List<Booking> pack = service.creerPack(client,
                new BookingPackCommand(offering, List.of(slot2, slot1), Set.of()));

        // Même ordre pour tous les clients : c'est ce qui évite l'interblocage entre deux packs
        assertThat(pack).extracting(Booking::slotId).containsExactly(slot1, slot2);
    }

    @Test
    void creerPack_createurReserveSaProprePrestation_leveSelfBookingException() {
        long creator = insertCreator("creator@bookings.test", "sub-creator-pack4");
        long offering = insertOffering(creator, 60, "100.00");
        long slot1 = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        long slot2 = insertSlot(creator, "2030-01-02T09:00+00:00", "2030-01-02T10:00+00:00");

        assertThatThrownBy(() -> service.creerPack(creator,
                new BookingPackCommand(offering, List.of(slot1, slot2), Set.of())))
                .isInstanceOf(SelfBookingException.class);
    }

    @Test
    void creerPack_prestationInconnue_leveOfferingNotFoundException() {
        long client = insertUser("client@bookings.test", "sub-client-pack5", "CLIENT");
        long creator = insertCreator("creator@bookings.test", "sub-creator-pack5");
        long slot1 = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        long slot2 = insertSlot(creator, "2030-01-02T09:00+00:00", "2030-01-02T10:00+00:00");

        assertThatThrownBy(() -> service.creerPack(client,
                new BookingPackCommand(999_999L, List.of(slot1, slot2), Set.of())))
                .isInstanceOf(OfferingNotFoundException.class);
    }

    @Test
    void changerStatut_transitionValide_enregistreLesQuatreValeurs() {
        long client = insertUser("client@bookings.test", "sub-client-7", "CLIENT");
        long creator = insertCreator("creator@bookings.test", "sub-creator-7");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));

        Booking confirmee = service.changerStatut(booking.id(), creator, "CONFIRMEE");

        assertThat(confirmee.status()).isEqualTo("CONFIRMEE");
        var historique = service.detail(booking.id(), client).historique();
        assertThat(historique).hasSize(2);
        var transition = historique.get(1);
        assertThat(transition.actorId()).isEqualTo(creator);
        assertThat(transition.previousStatus()).isEqualTo("EN_ATTENTE");
        assertThat(transition.newStatus()).isEqualTo("CONFIRMEE");
        assertThat(transition.changedAt()).isNotNull();
    }

    @Test
    void changerStatut_transitionInvalide_neModifieNiLeStatutNiLHistorique() {
        long client = insertUser("client@bookings.test", "sub-client-8", "CLIENT");
        long creator = insertCreator("creator@bookings.test", "sub-creator-8");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));

        assertThatThrownBy(() -> service.changerStatut(booking.id(), creator, "TERMINEE"))
                .isInstanceOf(InvalidBookingTransitionException.class);

        BookingDetail detail = service.detail(booking.id(), client);
        assertThat(detail.booking().status()).isEqualTo("EN_ATTENTE");
        assertThat(detail.historique()).hasSize(1);
    }

    @Test
    void changerStatut_transitionsSuccessives_conserveLHistoriqueDansLOrdreChronologique() {
        long client = insertUser("client@bookings.test", "sub-client-9", "CLIENT");
        long creator = insertCreator("creator@bookings.test", "sub-creator-9");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));

        service.changerStatut(booking.id(), creator, "CONFIRMEE");
        service.changerStatut(booking.id(), creator, "TERMINEE");

        var historique = service.detail(booking.id(), client).historique();
        assertThat(historique).hasSize(3);
        assertThat(historique.get(0).newStatus()).isEqualTo("EN_ATTENTE");
        assertThat(historique.get(1).newStatus()).isEqualTo("CONFIRMEE");
        assertThat(historique.get(2).newStatus()).isEqualTo("TERMINEE");
    }

    @Test
    void detail_demandeParUnTiers_refuseLAcces() {
        long client = insertUser("client@bookings.test", "sub-client-10", "CLIENT");
        long creator = insertCreator("creator@bookings.test", "sub-creator-10");
        long tiers = insertUser("tiers@bookings.test", "sub-tiers-10", "CLIENT");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));

        assertThatThrownBy(() -> service.detail(booking.id(), tiers))
                .isInstanceOf(BookingAccessDeniedException.class);
    }

    @Test
    void detail_reservationInconnue_renvoieBookingNotFound() {
        assertThatThrownBy(() -> service.detail(999_999L, 1L))
                .isInstanceOf(BookingNotFoundException.class);
    }

    // ── Accepter / refuser (#31) ────────────────────────────────────────────

    @Test
    void accepter_parLeCreateurConcerne_confirmeEtRenvoieLaVue() {
        long client = insertUser("client@bookings.test", "sub-client-accept", "CLIENT");
        long creator = insertCreator("creator@bookings.test", "sub-creator-accept");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));

        BookingView vue = service.accepter(booking.id(), creator);

        assertThat(vue.status()).isEqualTo("CONFIRMEE");
        assertThat(vue.client().email()).isEqualTo("client@bookings.test");
        assertThat(vue.offering().name()).isEqualTo("Prestation");
        assertThat(vue.slot().start()).isEqualTo(OffsetDateTime.parse("2030-01-01T09:00+00:00"));
    }

    @Test
    void accepter_parUnTiers_leveBookingAccessDeniedException() {
        long client = insertUser("client@bookings.test", "sub-client-accept2", "CLIENT");
        long creator = insertCreator("creator@bookings.test", "sub-creator-accept2");
        long tiers = insertCreator("tiers@bookings.test", "sub-tiers-accept2");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));

        assertThatThrownBy(() -> service.accepter(booking.id(), tiers))
                .isInstanceOf(BookingAccessDeniedException.class);
    }

    @Test
    void accepter_reservationPasEnAttente_leveInvalidBookingTransitionException() {
        long client = insertUser("client@bookings.test", "sub-client-accept3", "CLIENT");
        long creator = insertCreator("creator@bookings.test", "sub-creator-accept3");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));
        service.changerStatut(booking.id(), creator, "REFUSEE");

        assertThatThrownBy(() -> service.accepter(booking.id(), creator))
                .isInstanceOf(InvalidBookingTransitionException.class);
    }

    @Test
    void refuser_parLeCreateurConcerne_refuseEtEnregistreLeMessage() {
        long client = insertUser("client@bookings.test", "sub-client-refuse", "CLIENT");
        long creator = insertCreator("creator@bookings.test", "sub-creator-refuse");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));

        BookingView vue = service.refuser(booking.id(), creator, new RefuseCommand("Indisponible ce jour-là"));

        assertThat(vue.status()).isEqualTo("REFUSEE");
        assertThat(vue.refusalMessage()).isEqualTo("Indisponible ce jour-là");
    }

    @Test
    void refuser_sansMessage_refuseSansMessage() {
        long client = insertUser("client@bookings.test", "sub-client-refuse2", "CLIENT");
        long creator = insertCreator("creator@bookings.test", "sub-creator-refuse2");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));

        BookingView vue = service.refuser(booking.id(), creator, null);

        assertThat(vue.status()).isEqualTo("REFUSEE");
        assertThat(vue.refusalMessage()).isNull();
    }

    @Test
    void refuser_messageTropLong_leveIllegalArgumentException() {
        long client = insertUser("client@bookings.test", "sub-client-refuse3", "CLIENT");
        long creator = insertCreator("creator@bookings.test", "sub-creator-refuse3");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));
        String messageTropLong = "x".repeat(501);

        assertThatThrownBy(() -> service.refuser(booking.id(), creator, new RefuseCommand(messageTropLong)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void refuser_parUnTiers_leveBookingAccessDeniedException() {
        long client = insertUser("client@bookings.test", "sub-client-refuse4", "CLIENT");
        long creator = insertCreator("creator@bookings.test", "sub-creator-refuse4");
        long tiers = insertCreator("tiers@bookings.test", "sub-tiers-refuse4");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));

        assertThatThrownBy(() -> service.refuser(booking.id(), tiers, null))
                .isInstanceOf(BookingAccessDeniedException.class);
    }

    // ── Annulation par le client (#35) ───────────────────────────────────────

    @Test
    void annuler_plusDe48hAvantLeCreneau_passeAAnnuleeSansLaMarquerTardive() {
        long creator = insertCreator("creator@bookings.test", "sub-creator-annule1");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlotDansHeures(creator, 72);
        long client = insertUser("client@bookings.test", "sub-client-annule1", "CLIENT");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));

        BookingView vue = service.annuler(booking.id(), client);

        assertThat(vue.status()).isEqualTo("ANNULEE");
        assertThat(vue.lateCancellation()).isFalse();
    }

    /**
     * 48 h pile est gratuit (le seuil appartient à la plage gratuite, « 48 h ou davantage »).
     * Comparé à {@code bookingsClock} (#150, revue de #149) plutôt qu'à l'heure réelle : plus
     * besoin de marge pour absorber le temps d'exécution du test, la limite est exacte.
     */
    @Test
    void annuler_exactement48hAvantLeCreneau_estGratuite() {
        long creator = insertCreator("creator@bookings.test", "sub-creator-annule2");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlotDansHeures(creator, 48);
        long client = insertUser("client@bookings.test", "sub-client-annule2", "CLIENT");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));

        BookingView vue = service.annuler(booking.id(), client);

        assertThat(vue.lateCancellation()).isFalse();
    }

    @Test
    void annuler_moinsDe48hAvantLeCreneau_lEnregistreCommeTardive() {
        long creator = insertCreator("creator@bookings.test", "sub-creator-annule3");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlotDansHeures(creator, 2);
        long client = insertUser("client@bookings.test", "sub-client-annule3", "CLIENT");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));

        BookingView vue = service.annuler(booking.id(), client);

        assertThat(vue.status()).isEqualTo("ANNULEE");
        assertThat(vue.lateCancellation()).isTrue();
    }

    @Test
    void annuler_uneReservationConfirmee_lAnnuleAussi() {
        long creator = insertCreator("creator@bookings.test", "sub-creator-annule4");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlotDansHeures(creator, 72);
        long client = insertUser("client@bookings.test", "sub-client-annule4", "CLIENT");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));
        service.changerStatut(booking.id(), creator, "CONFIRMEE");

        BookingView vue = service.annuler(booking.id(), client);

        assertThat(vue.status()).isEqualTo("ANNULEE");
    }

    @Test
    void annuler_parUnAutreClient_leveBookingAccessDeniedException() {
        long creator = insertCreator("creator@bookings.test", "sub-creator-annule5");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlotDansHeures(creator, 72);
        long client = insertUser("client@bookings.test", "sub-client-annule5", "CLIENT");
        long unAutreClient = insertUser("autre@bookings.test", "sub-autre-annule5", "CLIENT");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));

        assertThatThrownBy(() -> service.annuler(booking.id(), unAutreClient))
                .isInstanceOf(BookingAccessDeniedException.class);
    }

    @Test
    void annuler_leCreateurDeLaReservation_leveBookingAccessDeniedExceptionAussi() {
        long creator = insertCreator("creator@bookings.test", "sub-creator-annule6");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlotDansHeures(creator, 72);
        long client = insertUser("client@bookings.test", "sub-client-annule6", "CLIENT");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));

        assertThatThrownBy(() -> service.annuler(booking.id(), creator))
                .isInstanceOf(BookingAccessDeniedException.class);
    }

    @Test
    void annuler_uneSecondeFois_leveInvalidBookingTransitionException() {
        long creator = insertCreator("creator@bookings.test", "sub-creator-annule7");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlotDansHeures(creator, 72);
        long client = insertUser("client@bookings.test", "sub-client-annule7", "CLIENT");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));
        service.annuler(booking.id(), client);

        assertThatThrownBy(() -> service.annuler(booking.id(), client))
                .isInstanceOf(InvalidBookingTransitionException.class);
    }

    @Test
    void annuler_libereLeCreneauPourUneNouvelleReservation() {
        long creator = insertCreator("creator@bookings.test", "sub-creator-annule8");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlotDansHeures(creator, 72);
        long premierClient = insertUser("premier@bookings.test", "sub-premier-annule8", "CLIENT");
        long secondClient = insertUser("second@bookings.test", "sub-second-annule8", "CLIENT");
        Booking premiere = service.creer(premierClient, new BookingCommand(offering, slot, Set.of()));

        service.annuler(premiere.id(), premierClient);
        Booking seconde = service.creer(secondClient, new BookingCommand(offering, slot, Set.of()));

        assertThat(seconde.status()).isEqualTo("EN_ATTENTE");
    }

    /** Revue de #149 : annuler un créneau déjà commencé n'aurait plus de sens côté créateur. */
    @Test
    void annuler_creneauDejaCommence_leveBookingAlreadyStartedException() {
        long creator = insertCreator("creator@bookings.test", "sub-creator-annule9");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlotDansHeures(creator, 72);
        long client = insertUser("client@bookings.test", "sub-client-annule9", "CLIENT");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));
        demarrerLeCreneau(slot, HORLOGE.instant().minusSeconds(1));

        assertThatThrownBy(() -> service.annuler(booking.id(), client))
                .isInstanceOf(BookingAlreadyStartedException.class);
    }

    // ── Tableau de bord créateur (#31) ──────────────────────────────────────

    @Test
    void listerPourCreateur_compteTousLesStatutsEtTrieParCreneauCroissant() {
        long creator = insertCreator("creator@bookings.test", "sub-creator-liste");
        long offering = insertOffering(creator, 60, "100.00");
        long slotTard = insertSlot(creator, "2030-01-02T09:00+00:00", "2030-01-02T10:00+00:00");
        long slotTot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        long client1 = insertUser("client1@bookings.test", "sub-client-liste1", "CLIENT");
        long client2 = insertUser("client2@bookings.test", "sub-client-liste2", "CLIENT");
        Booking enregistreTard = service.creer(client1, new BookingCommand(offering, slotTard, Set.of()));
        Booking enregistreTot = service.creer(client2, new BookingCommand(offering, slotTot, Set.of()));

        CreatorBookings mine = service.listerPourCreateur(creator);

        assertThat(mine.counts().keySet())
                .containsExactlyInAnyOrder("EN_ATTENTE", "CONFIRMEE", "REFUSEE", "ANNULEE", "EXPIREE", "TERMINEE");
        assertThat(mine.counts().get("EN_ATTENTE")).isEqualTo(2L);
        assertThat(mine.counts().get("CONFIRMEE")).isEqualTo(0L);
        assertThat(mine.bookings()).extracting(BookingView::id)
                .containsExactly(enregistreTot.id(), enregistreTard.id());
        assertThat(mine.bookings().get(0).creator().displayName()).isEqualTo("creator@bookings.test");
    }

    @Test
    void listerPourCreateur_reservationSansCreneauApparaitEnDernier() {
        long creator = insertCreator("creator@bookings.test", "sub-creator-liste2");
        long offering = insertOffering(creator, 60, "100.00");
        long slotConserve = insertSlot(creator, "2030-06-01T09:00+00:00", "2030-06-01T10:00+00:00");
        // Antérieur à slotConserve, mais supprimé ensuite : doit tout de même finir en dernier
        long slotASupprimer = insertSlot(creator, "2029-01-01T09:00+00:00", "2029-01-01T10:00+00:00");
        long client1 = insertUser("client1@bookings.test", "sub-client-liste3", "CLIENT");
        long client2 = insertUser("client2@bookings.test", "sub-client-liste4", "CLIENT");
        Booking avecCreneau = service.creer(client1, new BookingCommand(offering, slotConserve, Set.of()));
        Booking sansCreneauBientot = service.creer(client2, new BookingCommand(offering, slotASupprimer, Set.of()));
        service.changerStatut(sansCreneauBientot.id(), creator, "REFUSEE");
        jdbc.sql("DELETE FROM availability_slots WHERE id = :id").param("id", slotASupprimer).update();

        CreatorBookings mine = service.listerPourCreateur(creator);

        assertThat(mine.bookings()).extracting(BookingView::id)
                .containsExactly(avecCreneau.id(), sansCreneauBientot.id());
        assertThat(mine.bookings().get(1).slot()).isNull();
        assertThat(mine.bookings().get(1).offering()).isNotNull();
    }

    // ── Mes réservations, côté client (#34) ──────────────────────────────────

    @Test
    void listerPourClient_trieParCreneauCroissantEtNeVoitQueSesPropresReservations() {
        long creator = insertCreator("creator@bookings.test", "sub-creator-client-liste");
        long offering = insertOffering(creator, 60, "100.00");
        long slotTard = insertSlot(creator, "2030-01-02T09:00+00:00", "2030-01-02T10:00+00:00");
        long slotTot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        long moi = insertUser("moi@bookings.test", "sub-client-liste-moi", "CLIENT");
        long unAutreClient = insertUser("autre@bookings.test", "sub-client-liste-autre", "CLIENT");
        Booking laMienneTard = service.creer(moi, new BookingCommand(offering, slotTard, Set.of()));
        Booking laMienneTot = service.creer(moi, new BookingCommand(offering, slotTot, Set.of()));
        long slotAutre = insertSlot(creator, "2030-01-03T09:00+00:00", "2030-01-03T10:00+00:00");
        service.creer(unAutreClient, new BookingCommand(offering, slotAutre, Set.of()));

        List<BookingView> mesReservations = service.listerPourClient(moi);

        assertThat(mesReservations).extracting(BookingView::id)
                .containsExactly(laMienneTot.id(), laMienneTard.id());
        assertThat(mesReservations.get(0).creator().displayName()).isEqualTo("creator@bookings.test");
    }

    @Test
    void listerPourClient_plusieursCreateursDistincts_resoutChaqueNomAffiche() {
        long createur1 = insertCreator("createur1@bookings.test", "sub-creator-client-multi1");
        long createur2 = insertCreator("createur2@bookings.test", "sub-creator-client-multi2");
        long offering1 = insertOffering(createur1, 60, "100.00");
        long offering2 = insertOffering(createur2, 60, "100.00");
        long slot1 = insertSlot(createur1, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        long slot2 = insertSlot(createur2, "2030-01-02T09:00+00:00", "2030-01-02T10:00+00:00");
        long moi = insertUser("moi@bookings.test", "sub-client-multi", "CLIENT");
        service.creer(moi, new BookingCommand(offering1, slot1, Set.of()));
        service.creer(moi, new BookingCommand(offering2, slot2, Set.of()));

        List<BookingView> mesReservations = service.listerPourClient(moi);

        assertThat(mesReservations).extracting(v -> v.creator().displayName())
                .containsExactly("createur1@bookings.test", "createur2@bookings.test");
    }

    @Test
    void listerPourClient_reservationSansCreneauApparaitEnDernier() {
        long creator = insertCreator("creator@bookings.test", "sub-creator-client-sanscreneau");
        long offering = insertOffering(creator, 60, "100.00");
        long slotConserve = insertSlot(creator, "2030-06-01T09:00+00:00", "2030-06-01T10:00+00:00");
        long slotASupprimer = insertSlot(creator, "2029-01-01T09:00+00:00", "2029-01-01T10:00+00:00");
        long moi = insertUser("moi@bookings.test", "sub-client-sanscreneau", "CLIENT");
        Booking avecCreneau = service.creer(moi, new BookingCommand(offering, slotConserve, Set.of()));
        Booking sansCreneauBientot = service.creer(moi, new BookingCommand(offering, slotASupprimer, Set.of()));
        service.changerStatut(sansCreneauBientot.id(), creator, "REFUSEE");
        jdbc.sql("DELETE FROM availability_slots WHERE id = :id").param("id", slotASupprimer).update();

        List<BookingView> mesReservations = service.listerPourClient(moi);

        assertThat(mesReservations).extracting(BookingView::id)
                .containsExactly(avecCreneau.id(), sansCreneauBientot.id());
        assertThat(mesReservations.get(1).slot()).isNull();
    }

    // ── Événement publié à chaque changement de statut (#31) ────────────────

    @Test
    void creer_publieUnEvenementBookingStatusChanged(ApplicationEvents events) {
        long client = insertUser("client@bookings.test", "sub-client-event1", "CLIENT");
        long creator = insertCreator("creator@bookings.test", "sub-creator-event1");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");

        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));

        var evenement = events.stream(BookingStatusChanged.class).findFirst().orElseThrow();
        assertThat(evenement.bookingId()).isEqualTo(booking.id());
        assertThat(evenement.clientId()).isEqualTo(client);
        assertThat(evenement.creatorId()).isEqualTo(creator);
        assertThat(evenement.previousStatus()).isNull();
        assertThat(evenement.newStatus()).isEqualTo("EN_ATTENTE");
        assertThat(evenement.actorId()).isEqualTo(client);
        assertThat(evenement.occurredAt()).isEqualTo(booking.createdAt());
    }

    @Test
    void changerStatut_publieUnEvenementAvecLActeurEtLesDeuxStatuts(ApplicationEvents events) {
        long client = insertUser("client@bookings.test", "sub-client-event2", "CLIENT");
        long creator = insertCreator("creator@bookings.test", "sub-creator-event2");
        long offering = insertOffering(creator, 60, "100.00");
        long slot = insertSlot(creator, "2030-01-01T09:00+00:00", "2030-01-01T10:00+00:00");
        Booking booking = service.creer(client, new BookingCommand(offering, slot, Set.of()));

        service.changerStatut(booking.id(), creator, "CONFIRMEE");

        var transition = events.stream(BookingStatusChanged.class)
                .filter(e -> "CONFIRMEE".equals(e.newStatus()))
                .findFirst().orElseThrow();
        assertThat(transition.previousStatus()).isEqualTo("EN_ATTENTE");
        assertThat(transition.actorId()).isEqualTo(creator);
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

    private long insertOption(long offeringId, String extraPrice) {
        return jdbc.sql("""
                INSERT INTO offering_options (offering_id, name, extra_price)
                VALUES (:o, 'Option', :p) RETURNING id
                """)
                .param("o", offeringId).param("p", new BigDecimal(extraPrice))
                .query(Long.class).single();
    }

    private long insertSlot(long creatorId, String startsAt, String endsAt) {
        return insertSlot(creatorId, OffsetDateTime.parse(startsAt), OffsetDateTime.parse(endsAt));
    }

    /** Créneau d'une heure commençant dans {@code heures} heures (#35 : calcul des 48 h par rapport à {@link #HORLOGE}). */
    private long insertSlotDansHeures(long creatorId, long heures) {
        OffsetDateTime debut = OffsetDateTime.ofInstant(HORLOGE.instant(), ZoneOffset.UTC).plusHours(heures);
        return insertSlot(creatorId, debut, debut.plusHours(1));
    }

    /** Déplace un créneau pour qu'il commence à {@code debut} (durée d'une heure conservée). */
    private void demarrerLeCreneau(long slotId, Instant debut) {
        jdbc.sql("UPDATE availability_slots SET starts_at = :d, ends_at = :f WHERE id = :id")
                .param("d", OffsetDateTime.ofInstant(debut, ZoneOffset.UTC))
                .param("f", OffsetDateTime.ofInstant(debut.plus(Duration.ofHours(1)), ZoneOffset.UTC))
                .param("id", slotId)
                .update();
    }

    private long insertSlot(long creatorId, OffsetDateTime startsAt, OffsetDateTime endsAt) {
        return jdbc.sql("""
                INSERT INTO availability_slots (creator_id, starts_at, ends_at)
                VALUES (:c, :d, :f) RETURNING id
                """)
                .param("c", creatorId)
                .param("d", startsAt)
                .param("f", endsAt)
                .query(Long.class).single();
    }

    private void setSettings(long creatorId, int preavisHeures, int margeMinutes) {
        jdbc.sql("INSERT INTO scheduling_settings (creator_id, min_notice_hours, buffer_minutes) VALUES (:c, :p, :m)")
                .param("c", creatorId).param("p", preavisHeures).param("m", margeMinutes)
                .update();
    }
}
