package be.heh.clipclap.moderation.internal;

import be.heh.clipclap.users.UserApi;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Signaler un média ou un avis (#46). La liste des signalements est servie par le back-office (admin). */
@RestController
@RequestMapping("/api/reports")
class ReportController {

    private final ReportService reportService;
    private final UserApi userApi;

    ReportController(ReportService reportService, UserApi userApi) {
        this.reportService = reportService;
        this.userApi = userApi;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Report create(Authentication auth, @RequestBody ReportCommand command) {
        return reportService.signaler(userApi.requireCurrentUserId(auth), command);
    }
}
