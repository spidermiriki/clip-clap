package be.heh.clipclap.moderation.internal;

/** Le contenu à signaler n'existe pas (#46). */
class ReportTargetNotFoundException extends RuntimeException {

    ReportTargetNotFoundException(String targetType, long targetId) {
        super("Contenu introuvable : " + targetType + " " + targetId + ".");
    }
}
