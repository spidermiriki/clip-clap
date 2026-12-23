package be.heh.clipclap.reputation.internal;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
class ReputationConfig {

    /** Heure courante du délai de 30 jours pour laisser un avis (#45) : remplacée par une horloge figée dans les tests. */
    @Bean
    Clock reputationClock() {
        return Clock.systemUTC();
    }
}
