package be.heh.clipclap.bookings.internal;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/** Promo dégressive d'un pack (#43, scénarios 25 et 26). */
class PackDiscountTest {

    @ParameterizedTest(name = "{0} créneau(x) : {1} %")
    @CsvSource({"1, 0", "2, 5", "3, 5", "4, 10", "7, 10"})
    void percent_suitLesPaliers(int creneaux, int attendu) {
        assertThat(PackDiscount.percent(creneaux)).isEqualTo(attendu);
    }

    // 31,6635 est arrondi à 31,66 ; 4,7975 à 4,80 (mêmes cas dans frontend/src/promoPack.test.js)
    @ParameterizedTest(name = "{0} € dans un pack de {1} : {2} €")
    @CsvSource({
            "120.00, 1, 120.00",
            "120.00, 2, 114.00",
            "120.00, 4, 108.00",
            "33.33, 2, 31.66",
            "5.05, 2, 4.80"
    })
    void discountedPrice_deduitLaReductionEtArronditAuCentime(BigDecimal prix, int creneaux, BigDecimal attendu) {
        assertThat(PackDiscount.discountedPrice(prix, creneaux)).isEqualTo(attendu);
    }
}
