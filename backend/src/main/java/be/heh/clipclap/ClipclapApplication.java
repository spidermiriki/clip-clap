package be.heh.clipclap;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

// @EnableScheduling : expiration automatique des demandes de réservation (#36)
@SpringBootApplication
@EnableScheduling
public class ClipclapApplication {

	public static void main(String[] args) {
		SpringApplication.run(ClipclapApplication.class, args);
	}

}
