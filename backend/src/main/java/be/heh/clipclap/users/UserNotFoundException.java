package be.heh.clipclap.users;

public class UserNotFoundException extends RuntimeException {

    public UserNotFoundException() {
        super("Aucun compte utilisateur associé à ce token.");
    }
}
