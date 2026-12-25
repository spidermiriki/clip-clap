package be.heh.clipclap.creators;

/** Le stockage des médias n'a pas confirmé la suppression demandée par la modération (#48) : rien n'a été retiré de la base. */
public class MediaStorageUnavailableException extends RuntimeException {

    public MediaStorageUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
