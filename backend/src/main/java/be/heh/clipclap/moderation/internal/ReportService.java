package be.heh.clipclap.moderation.internal;

import be.heh.clipclap.moderation.ModerationApi;
import be.heh.clipclap.moderation.ReportedContent;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Signalements (#46) : tout utilisateur connecté peut signaler un média ou un avis, une seule fois
 * par contenu. Le traitement par l'administrateur (suppression, levée) est prévu en v1.0.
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
