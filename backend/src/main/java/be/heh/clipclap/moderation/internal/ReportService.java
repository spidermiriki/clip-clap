package be.heh.clipclap.moderation.internal;

import be.heh.clipclap.moderation.ModerationApi;
import be.heh.clipclap.moderation.NoOpenReportException;
import be.heh.clipclap.moderation.ReportedContent;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Signalements (#46) : tout utilisateur connecté peut signaler un média ou un avis, une seule fois
 * par contenu. L'administrateur les traite par contenu (#48) : suppression du contenu ou levée, et
 * dans les deux cas clôture de tous ses signalements ouverts.
 */
@Service
class ReportService implements ModerationApi {

    static final int MOTIF_MAX = 500;

    private final ReportRepository reports;
    private final ReportTargets targets;

    ReportService(ReportRepository reports, ReportTargets targets) {
        this.reports = reports;
        this.targets = targets;
    }

    @Transactional
    Report signaler(long reporterId, ReportCommand command) {
        if (command == null || command.targetId() == null || !ReportTargets.isKnownType(command.targetType())) {
            throw new IllegalArgumentException("Le type et l'identifiant du contenu sont obligatoires");
        }
        String targetType = command.targetType();
        long targetId = command.targetId();
        String reason = command.reason() == null || command.reason().isBlank() ? null : command.reason().strip();
        if (reason != null && reason.length() > MOTIF_MAX) {
            throw new IllegalArgumentException("Le motif ne doit pas dépasser " + MOTIF_MAX + " caractères");
        }
        if (targets.find(targetType, targetId).isEmpty()) {
            throw new ReportTargetNotFoundException(targetType, targetId);
        }
        if (reports.exists(reporterId, targetType, targetId)) {
            throw new AlreadyReportedException();
        }
        try {
            return reports.create(reporterId, targetType, targetId, reason);
        } catch (DuplicateKeyException e) {
            // Deux envois simultanés : la clé unique ne garde que le premier.
            throw new AlreadyReportedException();
        }
    }

    @Override
    @Transactional
    public void deleteReportedContent(String targetType, long targetId, long adminId) {
        exigerSignalementOuvert(targetType, targetId);
        // Le contenu d'abord : si son module échoue (stockage des médias indisponible), rien n'est clôturé
        targets.delete(targetType, targetId);
        reports.resolveOpen(targetType, targetId, "CONTENT_DELETED", adminId);
    }

    @Override
    @Transactional
    public void dismissReports(String targetType, long targetId, long adminId) {
        exigerSignalementOuvert(targetType, targetId);
        reports.resolveOpen(targetType, targetId, "DISMISSED", adminId);
    }

    private void exigerSignalementOuvert(String targetType, long targetId) {
        if (!ReportTargets.isKnownType(targetType)) {
            throw new IllegalArgumentException("Le type de contenu doit valoir MEDIA ou REVIEW");
        }
        if (!reports.hasOpen(targetType, targetId)) {
            throw new NoOpenReportException(targetType, targetId);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReportedContent> findReportedContents() {
        return reports.findGroups().stream()
                .map(group -> {
                    var preview = targets.find(group.targetType(), group.targetId());
                    return new ReportedContent(group.targetType(), group.targetId(),
                            preview.map(ReportTargets.Preview::text).orElse(null),
                            preview.map(ReportTargets.Preview::mediaType).orElse(null),
                            group.reportCount(), group.reasons(), group.lastReportedAt());
                })
                .toList();
    }
}
