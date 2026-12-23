package be.heh.clipclap.bookings.internal;

import be.heh.clipclap.TestcontainersConfiguration;
import be.heh.clipclap.bookings.Booking;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Atomicité d'un pack (#44, scénario 27) : tout ou rien. Volontairement sans {@code @Transactional},
 * contrairement à {@link BookingServiceImplTest} : la transaction du test engloberait celle du
 * service, et son annulation ne serait jamais observée. Les données sont donc supprimées à la main.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class BookingPackAtomiciteIT {

    @Autowired BookingServiceImpl service;
    @Autowired JdbcClient jdbc;

    private long lea;
    private long tom;
    private long creator;
    private long offering;

    @BeforeEach
    void insererLesDonnees() {
        lea = insertUser("lea", "CLIENT");
        tom = insertUser("tom", "CLIENT");
        creator = insertUser("createur", "CREATOR");
        jdbc.sql("INSERT INTO creator_profiles (user_id, display_name, validation_status) VALUES (:id, 'Créateur', 'VALIDATED')")
                .param("id", creator).update();
        offering = jdbc.sql("""
                INSERT INTO offerings (creator_id, name, duration_minutes, base_price)
                VALUES (:c, 'Prestation', 60, 100.00) RETURNING id
                """).param("c", creator).query(Long.class).single();
    }

    @AfterEach
    void supprimerLesDonnees() {
        // Les réservations d'abord : leur historique référence les utilisateurs sans cascade
        jdbc.sql("DELETE FROM bookings WHERE creator_id = :c").param("c", creator).update();
        jdbc.sql("DELETE FROM users WHERE id IN (:ids)").param("ids", List.of(lea, tom, creator)).update();
    }

    @Test
    void echecSurLeDeuxiemeCreneau_annuleAussiLePremierDejaInsere() {
        // Marge de 30 min : les deux créneaux sont libres, mais trop proches l'un de l'autre. Le refus
        // n'arrive donc qu'au second, une fois le pack et la première réservation insérés.
        jdbc.sql("INSERT INTO scheduling_settings (creator_id, min_notice_hours, buffer_minutes) VALUES (:c, 0, 30)")
                .param("c", creator).update();
        long slot1 = insertSlot("2030-01-01T09:00+00:00");
        long slot2 = insertSlot("2030-01-01T10:00+00:00");

        assertThatThrownBy(() -> service.creerPack(lea, pack(slot1, slot2)))
                .isInstanceOf(SlotNotBookableException.class);

        assertThat(compter("bookings")).isZero();
        assertThat(compter("booking_packs")).isZero();
        assertThat(service.creer(tom, new BookingCommand(offering, slot1, Set.of())).status())
                .as("le créneau libéré reste réservable").isEqualTo("EN_ATTENTE");
    }

    @Test
    void deuxPacksSimultanesSurLesMemesCreneaux_unSeulEstCreeEnEntier() throws Exception {
        long slot1 = insertSlot("2030-01-01T09:00+00:00");
        long slot2 = insertSlot("2030-01-02T09:00+00:00");
        long slot3 = insertSlot("2030-01-03T09:00+00:00");
        CyclicBarrier depart = new CyclicBarrier(2);

        List<List<Booking>> reussites = new ArrayList<>();
        List<Throwable> echecs = new ArrayList<>();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            // Ordres inversés : sans le tri de creerPack, les deux transactions pourraient s'interbloquer
            List<Future<List<Booking>>> demandes = List.of(
                    executor.submit(() -> {
                        depart.await(10, TimeUnit.SECONDS);
                        return service.creerPack(lea, pack(slot1, slot2, slot3));
                    }),
                    executor.submit(() -> {
                        depart.await(10, TimeUnit.SECONDS);
                        return service.creerPack(tom, pack(slot3, slot2, slot1));
                    }));
            for (Future<List<Booking>> demande : demandes) {
                try {
                    reussites.add(demande.get(30, TimeUnit.SECONDS));
                } catch (ExecutionException e) {
                    echecs.add(e.getCause());
                }
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(reussites).hasSize(1);
        assertThat(echecs).singleElement().isInstanceOf(SlotNotBookableException.class);
        assertThat(compter("bookings")).isEqualTo(3);
        assertThat(compter("booking_packs")).isEqualTo(1);
        long gagnant = reussites.get(0).get(0).clientId();
        assertThat(jdbc.sql("SELECT DISTINCT client_id FROM bookings WHERE creator_id = :c")
                .param("c", creator).query(Long.class).list()).containsExactly(gagnant);
    }

    private BookingPackCommand pack(Long... slotIds) {
        return new BookingPackCommand(offering, List.of(slotIds), Set.of());
    }

    /** Lignes de {@code bookings} ou {@code booking_packs} pour le créateur du test. */
    private long compter(String table) {
        return jdbc.sql("SELECT count(*) FROM " + table + " WHERE creator_id = :c")
                .param("c", creator).query(Long.class).single();
    }

    private long insertUser(String nom, String role) {
        return jdbc.sql("INSERT INTO users (email, sub, role) VALUES (:email, :sub, :role) RETURNING id")
                .param("email", nom + "@pack-atomicite.test").param("sub", "sub-pack-atomicite-" + nom).param("role", role)
                .query(Long.class).single();
    }

    /** Créneau d'une heure. */
    private long insertSlot(String debut) {
        OffsetDateTime startsAt = OffsetDateTime.parse(debut);
        return jdbc.sql("""
                INSERT INTO availability_slots (creator_id, starts_at, ends_at)
                VALUES (:c, :d, :f) RETURNING id
                """)
                .param("c", creator).param("d", startsAt).param("f", startsAt.plusHours(1))
                .query(Long.class).single();
    }
}
