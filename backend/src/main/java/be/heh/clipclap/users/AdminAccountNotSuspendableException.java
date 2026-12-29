package be.heh.clipclap.users;

/**
 * Un compte administrateur ne peut pas être suspendu (#174). Couvre aussi l'administrateur
 * qui voudrait suspendre son propre compte.
 */
public class AdminAccountNotSuspendableException extends RuntimeException {

	public AdminAccountNotSuspendableException() {
		super("Un compte administrateur ne peut pas être suspendu.");
	}

}
