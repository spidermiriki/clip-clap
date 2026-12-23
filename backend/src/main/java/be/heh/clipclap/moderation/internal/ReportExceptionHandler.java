package be.heh.clipclap.moderation.internal;

import be.heh.clipclap.users.UnauthenticatedException;
import be.heh.clipclap.users.UserNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = ReportController.class)
class ReportExceptionHandler {

    @ExceptionHandler(ReportTargetNotFoundException.class)
    ResponseEntity<ProblemDetail> handleTargetNotFound(ReportTargetNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "Contenu introuvable", ex.getMessage());
    }

    @ExceptionHandler(AlreadyReportedException.class)
    ResponseEntity<ProblemDetail> handleAlreadyReported(AlreadyReportedException ex) {
        return problem(HttpStatus.CONFLICT, "Déjà signalé", ex.getMessage());
    }

    @ExceptionHandler(UserNotFoundException.class)
    ResponseEntity<ProblemDetail> handleUserNotFound(UserNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "Utilisateur inconnu", ex.getMessage());
    }

    @ExceptionHandler(UnauthenticatedException.class)
    ResponseEntity<ProblemDetail> handleUnauthenticated(UnauthenticatedException ex) {
        return problem(HttpStatus.UNAUTHORIZED, null, ex.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> handleIllegalArgument(IllegalArgumentException ex) {
        return problem(HttpStatus.BAD_REQUEST, "Signalement invalide", ex.getMessage());
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String title, String detail) {
        var pd = ProblemDetail.forStatusAndDetail(status, detail);
        if (title != null) {
            pd.setTitle(title);
        }
        return ResponseEntity.status(status).body(pd);
    }
}
