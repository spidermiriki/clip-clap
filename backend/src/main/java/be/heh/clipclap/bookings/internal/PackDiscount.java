package be.heh.clipclap.bookings.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Promo dégressive d'un pack (#43) : 5 % dès 2 créneaux, 10 % dès 4. Classe sans Spring ni base de
 * données, pour tester la règle seule. Le frontend affiche le même calcul avant l'envoi
 * ({@code frontend/src/promoPack.js}) : modifier les deux ensemble.
 */
final class PackDiscount {

    private static final BigDecimal CENT = BigDecimal.valueOf(100);

    private PackDiscount() {}

    /** Pourcentage de réduction : 0, 5 ou 10. Le palier le plus haut est testé en premier. */
    static int percent(int slotCount) {
        if (slotCount >= 4) {
            return 10;
        }
        if (slotCount >= 2) {
            return 5;
        }
        return 0;
    }

    /**
     * Prix d'un créneau du pack, réduction déduite et arrondi au centime. L'arrondi porte sur chaque
     * créneau et non sur le total : le total du pack est ainsi toujours la somme exacte des prix
     * enregistrés sur ses réservations.
     */
    static BigDecimal discountedPrice(BigDecimal slotPrice, int slotCount) {
        return slotPrice.multiply(BigDecimal.valueOf(100L - percent(slotCount)))
                .divide(CENT, 2, RoundingMode.HALF_UP);
    }
}
