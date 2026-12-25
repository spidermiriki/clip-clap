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

    /**
     * Supprime un contenu signalé (#48, scénario 33) par l'API du module qui le possède, puis clôture
     * tous ses signalements ouverts. Un contenu déjà disparu est simplement clôturé.
     *
     * @param targetType {@code MEDIA} ou {@code REVIEW}
     * @param adminId    administrateur qui traite le signalement
     * @throws NoOpenReportException    si le contenu n'a aucun signalement ouvert
     * @throws IllegalArgumentException si le type est inconnu
     */
    void deleteReportedContent(String targetType, long targetId, long adminId);

    /**
     * Lève les signalements ouverts d'un contenu (#48, scénario 34) : le contenu est conservé.
     *
     * @throws NoOpenReportException    si le contenu n'a aucun signalement ouvert
     * @throws IllegalArgumentException si le type est inconnu
     */
    void dismissReports(String targetType, long targetId, long adminId);
}
