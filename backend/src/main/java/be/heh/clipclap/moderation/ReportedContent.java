package be.heh.clipclap.moderation;

import java.time.Instant;
import java.util.List;

/**
 * Un contenu signalé et ses signalements (#46), pour le back-office.
 *
 * @param targetType     {@code MEDIA} ou {@code REVIEW}
 * @param preview        URL du média ou texte de l'avis ; {@code null} si le contenu a été supprimé depuis
 * @param mediaType      {@code PHOTO} ou {@code VIDEO} pour un média, {@code null} sinon
 * @param reasons        motifs renseignés, du plus récent au plus ancien (les signalements sans motif n'y figurent pas)
 */
public record ReportedContent(String targetType, long targetId, String preview, String mediaType, int reportCount,
                              List<String> reasons, Instant lastReportedAt) {}
