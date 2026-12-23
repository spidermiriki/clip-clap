package be.heh.clipclap.moderation;

import java.util.List;

/**
 * API publique du module moderation, utilisable par les autres modules.
 */
public interface ModerationApi {

    /**
     * Contenus signalés (#46), regroupés par contenu, du plus récemment signalé au plus ancien.
     * Sans l'identité de ceux qui ont signalé : seuls le nombre de signalements et leurs motifs
     * sont exposés.
     */
    List<ReportedContent> findReportedContents();
}
