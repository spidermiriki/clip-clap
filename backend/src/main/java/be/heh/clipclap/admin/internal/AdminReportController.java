package be.heh.clipclap.admin.internal;

import be.heh.clipclap.moderation.ModerationApi;
import be.heh.clipclap.moderation.ReportedContent;
import be.heh.clipclap.users.UserApi;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Contenus signalés (#46, scénario 32) et leur traitement par contenu (#48, scénarios 33 et 34) :
 * supprimer le contenu ou lever les signalements. Le rôle ADMIN est exigé pour tout
 * {@code /api/admin/**} par la configuration de sécurité du module users.
 */
@RestController
@RequestMapping("/api/admin/reports")
class AdminReportController {

    private final ModerationApi moderationApi;
    private final UserApi userApi;

    AdminReportController(ModerationApi moderationApi, UserApi userApi) {
        this.moderationApi = moderationApi;
        this.userApi = userApi;
    }

    @GetMapping
    List<ReportedContent> list() {
        return moderationApi.findReportedContents();
    }

    @PostMapping("/{targetType}/{targetId}/delete-content")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteContent(Authentication auth, @PathVariable String targetType, @PathVariable long targetId) {
        moderationApi.deleteReportedContent(targetType, targetId, userApi.requireCurrentUserId(auth));
    }

    @PostMapping("/{targetType}/{targetId}/dismiss")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void dismiss(Authentication auth, @PathVariable String targetType, @PathVariable long targetId) {
        moderationApi.dismissReports(targetType, targetId, userApi.requireCurrentUserId(auth));
    }
}
