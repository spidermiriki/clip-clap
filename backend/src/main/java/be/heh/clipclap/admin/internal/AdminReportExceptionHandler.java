package be.heh.clipclap.admin.internal;

import be.heh.clipclap.creators.MediaStorageUnavailableException;
import be.heh.clipclap.moderation.NoOpenReportException;
import be.heh.clipclap.users.UnauthenticatedException;
import be.heh.clipclap.users.UserNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = AdminReportController.class)
class AdminReportExceptionHandler {

    @ExceptionHandler(NoOpenReportException.class)
    ResponseEntity<ProblemDetail> handleNoOpenReport(NoOpenReportException ex) {
        return problem(HttpStatus.NOT_FOUND, "Aucun signalement ouvert", ex.getMessage());
    }

    @ExceptionHandler(MediaStorageUnavailableException.class)
    ResponseEntity<ProblemDetail> handleStorageUnavailable(MediaStorageUnavailableException ex) {
        return problem(HttpStatus.BAD_GATEWAY, "Stockage indisponible", ex.getMessage());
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
        return problem(HttpStatus.BAD_REQUEST, "Requête invalide", ex.getMessage());
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String title, String detail) {
        var pd = ProblemDetail.forStatusAndDetail(status, detail);
        if (title != null) {
            pd.setTitle(title);
        }
        return ResponseEntity.status(status).body(pd);
    }
}
