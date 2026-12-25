package be.heh.clipclap.admin.internal;

import be.heh.clipclap.bookings.BookingApi;
import be.heh.clipclap.creators.CreatorProfileService;
import be.heh.clipclap.users.UserApi;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Statistiques de la plateforme pour l'administrateur (#52, wireframe 11). Chaque module compte
 * ses propres données ; admin ne fait que les assembler. Le rôle ADMIN est exigé pour tout
 * {@code /api/admin/**} par la configuration de sécurité du module users.
 */
@RestController
@RequestMapping("/api/admin/stats")
class AdminStatsController {

    /**
     * @param usersByRole comptes par rôle, suspendus compris
     * @param suspendedUsers comptes suspendus, tous rôles confondus
     * @param bookingsByStatus réservations par statut, un pack comptant une réservation par créneau
     * @param creatorsByValidation profils créateurs par statut de validation
     */
    record AdminStats(
            Map<String, Long> usersByRole,
            long suspendedUsers,
            Map<String, Long> bookingsByStatus,
            Map<String, Long> creatorsByValidation) {}

    private final UserApi userApi;
    private final BookingApi bookingApi;
    private final CreatorProfileService creatorProfileService;

    AdminStatsController(UserApi userApi, BookingApi bookingApi, CreatorProfileService creatorProfileService) {
        this.userApi = userApi;
        this.bookingApi = bookingApi;
        this.creatorProfileService = creatorProfileService;
    }

    @GetMapping
    AdminStats stats() {
        return new AdminStats(
                userApi.countByRole(),
                userApi.findAllSuspendedIds().size(),
                bookingApi.countByStatus(),
                creatorProfileService.countByValidationStatus());
    }
}
