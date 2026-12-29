package be.heh.clipclap.admin.internal;

import be.heh.clipclap.users.AdminAccountNotSuspendableException;
import be.heh.clipclap.users.UserNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = AdminUserController.class)
class AdminUserExceptionHandler {

    @ExceptionHandler(UserNotFoundException.class)
    ResponseEntity<ProblemDetail> handleNotFound(UserNotFoundException ex) {
        // Le message de l'exception parle du token du client connecté : ici, c'est l'id de l'URL
        return problem(HttpStatus.NOT_FOUND, "Compte introuvable", "Ce compte n'existe pas.");
    }

    @ExceptionHandler(AdminAccountNotSuspendableException.class)
    ResponseEntity<ProblemDetail> handleAdmin(AdminAccountNotSuspendableException ex) {
        return problem(HttpStatus.CONFLICT, "Compte administrateur", ex.getMessage());
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String title, String detail) {
        var pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setTitle(title);
        return ResponseEntity.status(status).body(pd);
    }
}
