package be.heh.clipclap.reputation.internal;

import be.heh.clipclap.users.UnauthenticatedException;
import be.heh.clipclap.users.UserNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = ReviewController.class)
class ReviewExceptionHandler {

    @ExceptionHandler(ReviewNotAllowedException.class)
    ResponseEntity<ProblemDetail> handleNotAllowed(ReviewNotAllowedException ex) {
        return problem(HttpStatus.NOT_FOUND, "Prestation terminée introuvable", ex.getMessage());
    }

    @ExceptionHandler(ReviewNotFoundException.class)
    ResponseEntity<ProblemDetail> handleNotFound(ReviewNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "Avis introuvable", ex.getMessage());
    }

    @ExceptionHandler(ReviewAlreadyExistsException.class)
    ResponseEntity<ProblemDetail> handleAlreadyExists(ReviewAlreadyExistsException ex) {
        return problem(HttpStatus.CONFLICT, "Avis déjà laissé", ex.getMessage());
    }

    @ExceptionHandler(ReviewPeriodExpiredException.class)
    ResponseEntity<ProblemDetail> handlePeriodExpired(ReviewPeriodExpiredException ex) {
        return problem(HttpStatus.CONFLICT, "Délai dépassé", ex.getMessage());
    }

    @ExceptionHandler(ReviewRemovedByModerationException.class)
    ResponseEntity<ProblemDetail> handleRemovedByModeration(ReviewRemovedByModerationException ex) {
        return problem(HttpStatus.CONFLICT, "Avis supprimé par la modération", ex.getMessage());
    }

    @ExceptionHandler(NotACreatorException.class)
    ResponseEntity<ProblemDetail> handleNotACreator(NotACreatorException ex) {
        return problem(HttpStatus.FORBIDDEN, "Réservé aux créateurs", ex.getMessage());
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
        return problem(HttpStatus.BAD_REQUEST, "Avis invalide", ex.getMessage());
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String title, String detail) {
        var pd = ProblemDetail.forStatusAndDetail(status, detail);
        if (title != null) {
            pd.setTitle(title);
        }
        return ResponseEntity.status(status).body(pd);
    }
}
