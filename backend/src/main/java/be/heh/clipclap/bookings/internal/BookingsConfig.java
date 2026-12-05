package be.heh.clipclap.bookings.internal;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
class BookingsConfig {

    /** Heure courante de l'expiration automatique (#36) et du passage à Terminée (#37) : remplacée par une horloge figée dans les tests. */
    @Bean
    Clock bookingsClock() {
        return Clock.systemUTC();
    }
}
