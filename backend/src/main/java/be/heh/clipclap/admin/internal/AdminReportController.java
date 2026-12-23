package be.heh.clipclap.admin.internal;

import be.heh.clipclap.moderation.ModerationApi;
import be.heh.clipclap.moderation.ReportedContent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Contenus signalés, en lecture seule (#46, scénario 32) : leur traitement est prévu en v1.0. */
@RestController
@RequestMapping("/api/admin/reports")
class AdminReportController {

    private final ModerationApi moderationApi;

    AdminReportController(ModerationApi moderationApi) {
        this.moderationApi = moderationApi;
    }

    @GetMapping
    List<ReportedContent> list() {
        return moderationApi.findReportedContents();
    }
}
