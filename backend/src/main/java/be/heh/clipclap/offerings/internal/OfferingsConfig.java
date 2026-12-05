package be.heh.clipclap.offerings.internal;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
class OfferingsConfig {

    /**
     * Heure courante du préavis (#28) : remplacée par une horloge figée dans les tests.
     * {@code @Primary} depuis qu'un second bean {@code Clock} (bookings, #36/#37) existe : sans elle,
     * Spring Modulith (son module Moments, qui demande un {@code Clock} optionnel) ne saurait plus
     * en choisir un. Sans effet sur les injections explicitement nommées (chaque module réclame la
     * sienne par le nom du paramètre).
     */
    @Bean
    @Primary
    Clock offeringsClock() {
        return Clock.systemUTC();
    }
}
