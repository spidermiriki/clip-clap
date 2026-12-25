package be.heh.clipclap.moderation;

/** Aucun signalement ouvert sur ce contenu (#48) : jamais signalé, ou déjà traité. */
public class NoOpenReportException extends RuntimeException {

    public NoOpenReportException(String targetType, long targetId) {
        super("Aucun signalement ouvert sur le contenu " + targetType + " " + targetId + ".");
    }
}
