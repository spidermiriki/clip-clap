package be.heh.clipclap.moderation.internal;

/** Ce contenu a déjà été signalé par la même personne (#46). */
class AlreadyReportedException extends RuntimeException {

    AlreadyReportedException() {
        super("Vous avez déjà signalé ce contenu.");
    }
}
