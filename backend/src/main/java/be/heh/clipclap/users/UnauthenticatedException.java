package be.heh.clipclap.users;

public class UnauthenticatedException extends RuntimeException {

    public UnauthenticatedException() {
        super("Authentification requise.");
    }
}
