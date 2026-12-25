package be.heh.clipclap.bookings.internal;

import be.heh.clipclap.bookings.Booking;
import be.heh.clipclap.bookings.BookingDetail;
import be.heh.clipclap.bookings.BookingStatusChanged;
import be.heh.clipclap.bookings.BookingView;
import be.heh.clipclap.bookings.CreatorBookings;
import be.heh.clipclap.creators.CreatorProfile;
import be.heh.clipclap.creators.CreatorProfileService;
import be.heh.clipclap.offerings.AvailabilityApi;
import be.heh.clipclap.offerings.OfferingApi;
import be.heh.clipclap.users.UserApi;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Création d'une réservation (#29), acceptation/refus (#31) et autres transitions de statut,
 * avec journalisation (#39) et publication d'un événement à chaque changement (#31, réutilisé
 * par l'annulation #35, l'expiration automatique #36 et le passage à « Terminée » #37).
 */
@Service
class BookingServiceImpl {

    /** Statuts possibles, dans l'ordre où {@link #listerPourCreateur} et {@link BookingApiImpl} les affichent. */
    static final List<String> STATUTS = List.of(
            "EN_ATTENTE", "CONFIRMEE", "REFUSEE", "ANNULEE", "EXPIREE", "TERMINEE");

    /** Transitions autorisées, statut de départ → statuts d'arrivée possibles. */
    private static final Map<String, Set<String>> TRANSITIONS_AUTORISEES = Map.of(
            "EN_ATTENTE", Set.of("CONFIRMEE", "REFUSEE", "ANNULEE", "EXPIREE"),
            "CONFIRMEE", Set.of("ANNULEE", "TERMINEE")
    );

    /** Délai au-delà duquel une demande non traitée expire automatiquement (#36, scénario 19). */
    private static final Duration DELAI_EXPIRATION = Duration.ofDays(7);

    private final BookingRepository bookings;
    private final OfferingApi offeringApi;
    private final AvailabilityApi availabilityApi;
    private final CreatorProfileService creatorProfiles;
    private final UserApi userApi;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    BookingServiceImpl(BookingRepository bookings, OfferingApi offeringApi, AvailabilityApi availabilityApi,
                       CreatorProfileService creatorProfiles, UserApi userApi, ApplicationEventPublisher events,
                       @Qualifier("bookingsClock") Clock bookingsClock) {
        this.bookings = bookings;
        this.offeringApi = offeringApi;
        this.availabilityApi = availabilityApi;
        this.creatorProfiles = creatorProfiles;
        this.userApi = userApi;
        this.events = events;
        this.clock = bookingsClock;
    }

    @Transactional
    Booking creer(long clientId, BookingCommand command) {
        if (command == null || command.offeringId() == null || command.slotId() == null) {
            throw new IllegalArgumentException("La prestation et le créneau sont obligatoires");
        }
        var offering = offeringApi.findOffering(command.offeringId())
                .orElseThrow(() -> new OfferingNotFoundException(command.offeringId()));
        if (offering.creatorUserId() == clientId) {
            throw new SelfBookingException();
        }
        availabilityApi.findSlot(command.slotId())
                .orElseThrow(() -> new SlotNotFoundException(command.slotId()));
        if (!availabilityApi.isBookable(command.slotId(), command.offeringId())) {
            throw new SlotNotBookableException(command.slotId());
        }
        Set<Long> optionIds = command.optionIds() == null ? Set.of() : command.optionIds();
        var quote = offeringApi.quote(command.offeringId(), optionIds)
                .orElseThrow(() -> new OfferingNotFoundException(command.offeringId()));

        Booking booking;
        try {
            // uq_bookings_slot_active (#30) : si une autre réservation active a été créée sur ce
            // créneau entre le recontrôle isBookable ci-dessus et cet INSERT, la contrainte
            // d'unicité en base l'empêche — recontrôle synchrone et contrainte couvrent deux
            // fenêtres différentes (avant/pendant l'écriture), la seconde seule est fiable sous
            // concurrence réelle (scénario 21).
            booking = bookings.create(clientId, offering.creatorUserId(),
                    command.offeringId(), command.slotId(), quote.total());
        } catch (DuplicateKeyException e) {
            throw new SlotNotBookableException(command.slotId());
        }
        bookings.insertHistoryEntry(booking.id(), clientId, null, booking.status());
        events.publishEvent(new BookingStatusChanged(booking.id(), clientId, offering.creatorUserId(),
                null, booking.status(), clientId, booking.createdAt()));
        return booking;
    }

    /**
     * Réservation multiple en pack (#41) : plusieurs créneaux de la même prestation réunis en une
     * seule demande (wireframe 06). Chaque créneau suit exactement les mêmes règles qu'une
     * réservation simple (prestation validée, anti-collision, préavis, marge), y compris vis-à-vis
     * des autres créneaux du pack — seul {@code booking_pack_id} les distingue, posé une fois pour
     * toutes par {@code booking_packs} avant l'insertion. Une seule transaction : si un créneau
     * échoue (déjà pris entre temps, par exemple), aucun des bookings du pack n'est créé (tout ou
     * rien, #44 affine le cas concurrent). Chaque booking garde son prix, promo
     * dégressive déduite ({@link PackDiscount}, #43).
     */
    @Transactional
    List<Booking> creerPack(long clientId, BookingPackCommand command) {
        if (command == null || command.offeringId() == null || command.slotIds() == null) {
            throw new IllegalArgumentException("La prestation et les créneaux sont obligatoires");
        }
        if (command.slotIds().stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Un créneau du pack n'a pas d'identifiant");
        }
        // Triés : deux packs simultanés sur les mêmes créneaux les insèrent dans le même ordre. Le
        // second attend le premier puis reçoit un 409, au lieu d'un interblocage en base (deadlock).
        Set<Long> slotIds = new TreeSet<>(command.slotIds());
        if (slotIds.size() < 2) {
            throw new IllegalArgumentException("Un pack doit regrouper au moins deux créneaux distincts");
        }
        var offering = offeringApi.findOffering(command.offeringId())
                .orElseThrow(() -> new OfferingNotFoundException(command.offeringId()));
        if (offering.creatorUserId() == clientId) {
            throw new SelfBookingException();
        }
        Set<Long> optionIds = command.optionIds() == null ? Set.of() : command.optionIds();
        var quote = offeringApi.quote(command.offeringId(), optionIds)
                .orElseThrow(() -> new OfferingNotFoundException(command.offeringId()));

        // Recontrôle synchrone de chaque créneau avant toute écriture (même raisonnement que #29) :
        // le pack entier échoue dès le premier créneau indisponible, rien n'est encore en base.
        for (Long slotId : slotIds) {
            availabilityApi.findSlot(slotId).orElseThrow(() -> new SlotNotFoundException(slotId));
            if (!availabilityApi.isBookable(slotId, command.offeringId())) {
                throw new SlotNotBookableException(slotId);
            }
        }

        // Même prix pour tous les créneaux du pack, figé à la création comme pour une réservation simple
        var slotPrice = PackDiscount.discountedPrice(quote.total(), slotIds.size());
        long packId = bookings.createPack(clientId, offering.creatorUserId(), command.offeringId());
        List<Booking> created = new ArrayList<>();
        for (Long slotId : slotIds) {
            // Second contrôle, une fois les créneaux précédents du pack insérés : la même transaction
            // les voit déjà comme réservés, la marge s'applique donc aussi entre créneaux du pack.
            if (!availabilityApi.isBookable(slotId, command.offeringId())) {
                throw new SlotNotBookableException(slotId);
            }
            Booking booking;
            try {
                // uq_bookings_slot_active (#30) : même fenêtre de concurrence que #29, entre le
                // recontrôle ci-dessus et cet INSERT — la transaction entière est annulée.
                booking = bookings.create(clientId, offering.creatorUserId(), command.offeringId(), slotId,
                        slotPrice, packId);
            } catch (DuplicateKeyException e) {
                throw new SlotNotBookableException(slotId);
            }
            bookings.insertHistoryEntry(booking.id(), clientId, null, booking.status());
            events.publishEvent(new BookingStatusChanged(booking.id(), clientId, offering.creatorUserId(),
                    null, booking.status(), clientId, booking.createdAt()));
            created.add(booking);
        }
        return created;
    }

    @Transactional
    Booking changerStatut(long bookingId, Long actorId, String nouveauStatut) {
        return changerStatut(bookingId, actorId, nouveauStatut, null, false);
    }

    /** {@code actorId} est {@code null} pour une transition automatique (expiration, #36). */
    @Transactional
    Booking changerStatut(long bookingId, Long actorId, String nouveauStatut, String refusalMessage) {
        return changerStatut(bookingId, actorId, nouveauStatut, refusalMessage, false);
    }

    /**
     * Surcharge qui fixe aussi l'annulation tardive (#35) ; {@code false} pour toute transition
     * autre que l'annulation. Le statut et la libération du créneau (via {@code
     * uq_bookings_slot_active}, qui ne porte que sur En attente/Confirmée) changent dans le même
     * {@code UPDATE} : aucun état intermédiaire où l'un aurait changé sans l'autre.
     */
    @Transactional
    Booking changerStatut(long bookingId, Long actorId, String nouveauStatut, String refusalMessage,
                          boolean lateCancellation) {
        Booking booking = bookings.findById(bookingId)
                .orElseThrow(() -> new BookingNotFoundException(bookingId));
        String statutActuel = booking.status();

        if (!TRANSITIONS_AUTORISEES.getOrDefault(statutActuel, Set.of()).contains(nouveauStatut)) {
            throw new InvalidBookingTransitionException(statutActuel, nouveauStatut);
        }

        // La mise à jour porte elle-même la condition de statut (pas de verrou explicite) : si une
        // requête concurrente — ou répétée (#35) — a déjà changé le statut entre notre lecture et
        // cette écriture, aucune ligne n'est modifiée et aucun historique n'est écrit pour cette
        // transition.
        if (!bookings.updateStatusSiActuel(bookingId, statutActuel, nouveauStatut, refusalMessage, lateCancellation)) {
            String statutReel = bookings.findById(bookingId)
                    .orElseThrow(() -> new BookingNotFoundException(bookingId))
                    .status();
            throw new InvalidBookingTransitionException(statutReel, nouveauStatut);
        }

        bookings.insertHistoryEntry(bookingId, actorId, statutActuel, nouveauStatut);
        events.publishEvent(new BookingStatusChanged(bookingId, booking.clientId(), booking.creatorId(),
                statutActuel, nouveauStatut, actorId, Instant.now()));
        return bookings.findById(bookingId).orElseThrow(() -> new BookingNotFoundException(bookingId));
    }

    /** Accepter (#31) : seul le créateur concerné peut confirmer une demande En attente. */
    @Transactional
    BookingView accepter(long bookingId, long actorId) {
        Booking avant = requireCreateur(bookingId, actorId);
        Booking booking;
        try {
            booking = changerStatut(bookingId, actorId, "CONFIRMEE");
        } catch (DuplicateKeyException e) {
            // uq_bookings_slot_active : changerStatut ne fait qu'un UPDATE sur la ligne déjà
            // active pour ce créneau, jamais un INSERT — inatteignable avec le schéma actuel,
            // gardé en garde-fou défensif (revue de #31 avec @spidermiriki).
            throw new SlotNotBookableException(avant.slotId());
        }
        return toViews(List.of(booking)).get(0);
    }

    /** Refuser (#31) : message facultatif, 500 caractères au plus, visible du client (#34). */
    @Transactional
    BookingView refuser(long bookingId, long actorId, RefuseCommand command) {
        requireCreateur(bookingId, actorId);
        String message = command == null ? null : command.message();
        if (message != null && message.length() > 500) {
            throw new IllegalArgumentException("Le message de refus dépasse 500 caractères");
        }
        Booking booking = changerStatut(bookingId, actorId, "REFUSEE", message);
        return toViews(List.of(booking)).get(0);
    }

    /**
     * Annuler (#35) : seul le client concerné peut annuler une demande En attente ou Confirmée,
     * tant que le créneau n'a pas commencé (revue de #149 : annuler un créneau déjà entamé
     * n'aurait plus de sens côté créateur). Gratuite à 48 h ou plus du créneau, enregistrée comme
     * tardive en-dessous (visible du créateur via {@link BookingView#lateCancellation}) — dans
     * les deux cas le statut passe à Annulée et le créneau redevient réservable.
     */
    @Transactional
    BookingView annuler(long bookingId, long actorId) {
        Booking avant = requireClient(bookingId, actorId);
        requireCreneauNonCommence(avant);
        Booking booking = changerStatut(bookingId, actorId, "ANNULEE", null, estTardive(avant));
        return toViews(List.of(booking)).get(0);
    }

    /**
     * À moins de 48 h du début du créneau (#35). Calculé côté serveur, jamais fourni par le
     * client. {@code bookingsClock} (#150, revue de #149) plutôt que {@code Instant.now()} : rend
     * la limite des 48 h testable à l'exacte seconde avec une horloge figée.
     */
    private boolean estTardive(Booking booking) {
        return availabilityApi.findSlot(booking.slotId())
                .map(slot -> Duration.between(clock.instant(), slot.start().toInstant()).compareTo(Duration.ofHours(48)) < 0)
                .orElse(false);
    }

    /**
     * {@code slotId} est garanti non nul ici : {@code SlotUsageChecker} empêche de supprimer le
     * créneau d'une réservation active (En attente/Confirmée, #133). Si jamais il restait
     * introuvable, l'annulation est autorisée plutôt que bloquée par une vérification devenue
     * impossible à faire (même raisonnement que {@code requireCreneauCommence} en #37).
     */
    private void requireCreneauNonCommence(Booking booking) {
        availabilityApi.findSlot(booking.slotId()).ifPresent(slot -> {
            if (!slot.start().toInstant().isAfter(clock.instant())) {
                throw new BookingAlreadyStartedException(booking.id());
            }
        });
    }

    private Booking requireClient(long bookingId, long actorId) {
        Booking booking = bookings.findById(bookingId)
                .orElseThrow(() -> new BookingNotFoundException(bookingId));
        if (booking.clientId() != actorId) {
            throw new BookingAccessDeniedException();
        }
        return booking;
    }

    /**
     * Expiration automatique (#36, scénario 19) : toute demande En attente depuis au moins
     * {@link #DELAI_EXPIRATION}, ou dont le créneau a déjà commencé (revue de #144 reprise sur
     * #150 : « accepter une demande dont le créneau est déjà passé reste possible » devait être
     * traité ici). Appelée par {@code BookingExpirationScheduler}. {@code actorId} vaut
     * {@code null} (aucun utilisateur ne déclenche cette transition).
     * <p>
     * Pas de {@code @Transactional} sur cette méthode elle-même : chaque {@link #changerStatut}
     * garde sa propre transaction, pour qu'une erreur sur une réservation n'annule pas celles déjà
     * expirées dans le même passage. Idempotente — relancer ce job ne modifie plus les demandes
     * déjà expirées (la lecture ne renvoie que celles encore En attente) ni celles traitées par le
     * créateur entre-temps (la garde par statut de {@code changerStatut}, déjà utilisée pour la
     * concurrence, rejette alors la transition au lieu d'écraser sa décision).
     */
    int expirerLesDemandesNonTraitees() {
        Instant maintenant = clock.instant();
        OffsetDateTime seuilAnciennete = OffsetDateTime.ofInstant(maintenant.minus(DELAI_EXPIRATION), ZoneOffset.UTC);
        OffsetDateTime seuilCreneauCommence = OffsetDateTime.ofInstant(maintenant, ZoneOffset.UTC);
        Set<Long> aExpirer = new LinkedHashSet<>(bookings.findEnAttenteCreeesAuPlusTard(seuilAnciennete));
        aExpirer.addAll(bookings.findEnAttenteCreneauCommenceAvant(seuilCreneauCommence));
        int expirees = 0;
        for (long bookingId : aExpirer) {
            try {
                changerStatut(bookingId, null, "EXPIREE");
                expirees++;
            } catch (InvalidBookingTransitionException e) {
                // Déjà traitée (acceptée/refusée/annulée) entre la lecture ci-dessus et cette
                // écriture : la décision du créateur ou du client est préservée, pas une erreur.
            }
        }
        return expirees;
    }

    /**
     * Terminer (#37) : seul le créateur concerné peut clôturer une prestation Confirmée, à partir
     * de l'heure de début du créneau. Ouvre la période d'avis de 30 jours (reputation, v0.3) via
     * {@link BookingView#completedAt}. Le contrôle de statut est fait ici, avant celui du créneau,
     * pour que l'erreur renvoyée corresponde toujours à la première condition violée (409
     * « transition invalide » avant 409 « pas encore commencée »), quel que soit l'état du créneau.
     */
    @Transactional
    BookingView terminer(long bookingId, long actorId) {
        Booking avant = requireCreateur(bookingId, actorId);
        if (!"CONFIRMEE".equals(avant.status())) {
            throw new InvalidBookingTransitionException(avant.status(), "TERMINEE");
        }
        requireCreneauCommence(avant);
        Booking booking = changerStatut(bookingId, actorId, "TERMINEE");
        return toViews(List.of(booking)).get(0);
    }

    /**
     * {@code slotId} est garanti non nul ici : {@code SlotUsageChecker} empêche de supprimer le
     * créneau d'une réservation active (En attente/Confirmée, #133). Si jamais il restait
     * introuvable, la clôture est autorisée plutôt que bloquée par une vérification devenue
     * impossible à faire (même raisonnement que {@code estTardive} en #35).
     */
    private void requireCreneauCommence(Booking booking) {
        availabilityApi.findSlot(booking.slotId()).ifPresent(slot -> {
            if (slot.start().toInstant().isAfter(clock.instant())) {
                throw new BookingNotStartedException(booking.id());
            }
        });
    }

    /** Réservations reçues par le créateur connecté (#31), avec le compte de chaque statut. */
    CreatorBookings listerPourCreateur(long creatorId) {
        List<Booking> mine = bookings.findByCreator(creatorId);
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String statut : STATUTS) {
            counts.put(statut, 0L);
        }
        for (Booking booking : mine) {
            counts.merge(booking.status(), 1L, Long::sum);
        }
        return new CreatorBookings(counts, toViews(mine));
    }

    /** Réservations du client connecté (#34), créneau croissant, sans créneau en dernier. */
    List<BookingView> listerPourClient(long clientId) {
        return toViews(bookings.findByClient(clientId));
    }

    BookingDetail detail(long bookingId, long requesterId) {
        Booking booking = bookings.findById(bookingId)
                .orElseThrow(() -> new BookingNotFoundException(bookingId));

        if (requesterId != booking.clientId() && requesterId != booking.creatorId()) {
            throw new BookingAccessDeniedException();
        }

        return new BookingDetail(booking, bookings.findHistory(bookingId));
    }

    private Booking requireCreateur(long bookingId, long actorId) {
        Booking booking = bookings.findById(bookingId)
                .orElseThrow(() -> new BookingNotFoundException(bookingId));
        if (booking.creatorId() != actorId) {
            throw new BookingAccessDeniedException();
        }
        return booking;
    }

    /**
     * Vue enrichie (#31), par lot : un seul appel à {@link UserApi#findEmails} pour tous les
     * clients de la liste, un nom de créateur mis en cache par identifiant déjà résolu.
     */
    private List<BookingView> toViews(List<Booking> mine) {
        if (mine.isEmpty()) {
            return List.of();
        }
        Set<Long> clientIds = mine.stream().map(Booking::clientId).collect(Collectors.toSet());
        Map<Long, String> emails = userApi.findEmails(clientIds);
        Map<Long, String> displayNames = new HashMap<>();
        return mine.stream().map(booking -> toView(booking, emails, displayNames)).toList();
    }

    private BookingView toView(Booking booking, Map<Long, String> emails, Map<Long, String> displayNames) {
        BookingView.OfferingSummary offering = booking.offeringId() == null ? null
                : offeringApi.findOffering(booking.offeringId())
                        .map(o -> new BookingView.OfferingSummary(o.id(), o.name()))
                        .orElse(null);
        BookingView.SlotSummary slot = booking.slotId() == null ? null
                : availabilityApi.findSlot(booking.slotId())
                        .map(s -> new BookingView.SlotSummary(s.start(), s.end()))
                        .orElse(null);
        var client = new BookingView.ClientSummary(booking.clientId(), emails.get(booking.clientId()));
        String displayName = displayNames.computeIfAbsent(booking.creatorId(),
                id -> creatorProfiles.findByUserId(id).map(CreatorProfile::displayName).orElse(null));
        var creator = new BookingView.CreatorSummary(booking.creatorId(), displayName);
        // Une seule ligne d'historique peut avoir new_status = 'TERMINEE' (transition unique,
        // terminale : aucune sortie depuis TERMINEE dans TRANSITIONS_AUTORISEES) — inutile de
        // chercher plus loin que la première trouvée.
        Instant completedAt = "TERMINEE".equals(booking.status())
                ? bookings.findCompletedAt(booking.id()).orElse(null)
                : null;
        return new BookingView(booking.id(), booking.status(), booking.totalPrice(), booking.createdAt(),
                offering, slot, client, creator, booking.refusalMessage(), booking.lateCancellation(), completedAt,
                booking.packId());
    }
}
