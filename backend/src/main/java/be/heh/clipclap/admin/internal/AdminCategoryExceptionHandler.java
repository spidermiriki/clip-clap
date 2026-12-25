package be.heh.clipclap.admin.internal;

import be.heh.clipclap.catalog.CategoryNameTakenException;
import be.heh.clipclap.catalog.CategoryNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = AdminCategoryController.class)
class AdminCategoryExceptionHandler {

    @ExceptionHandler(CategoryNotFoundException.class)
    ResponseEntity<ProblemDetail> handleNotFound(CategoryNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "Catégorie introuvable", ex.getMessage());
    }

    @ExceptionHandler(CategoryNameTakenException.class)
    ResponseEntity<ProblemDetail> handleNameTaken(CategoryNameTakenException ex) {
        return problem(HttpStatus.CONFLICT, "Nom déjà utilisé", ex.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> handleIllegalArgument(IllegalArgumentException ex) {
        return problem(HttpStatus.BAD_REQUEST, "Catégorie invalide", ex.getMessage());
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String title, String detail) {
        var pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setTitle(title);
        return ResponseEntity.status(status).body(pd);
    }
}
