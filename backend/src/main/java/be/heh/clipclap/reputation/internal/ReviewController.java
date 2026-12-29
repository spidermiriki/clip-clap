package be.heh.clipclap.reputation.internal;

import be.heh.clipclap.users.UserApi;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Avis du client connecté (#45) et avis reçus par le créateur connecté (#179). Les avis publics d'un
 * créateur sont servis par son profil public (catalog).
 */
@RestController
@RequestMapping("/api/reviews")
class ReviewController {

    private final ReviewService reviewService;
    private final UserApi userApi;

    ReviewController(ReviewService reviewService, UserApi userApi) {
        this.reviewService = reviewService;
        this.userApi = userApi;
    }

    @GetMapping("/mine")
    MyReviews mine(Authentication auth) {
        return reviewService.mesAvis(userApi.requireCurrentUserId(auth));
    }

    /** Tableau de bord créateur (#179) : note moyenne, avis reçus et délai moyen de réponse. */
    @GetMapping("/received")
    ReceivedReviews received(Authentication auth) {
        // Sans token, la route est déjà refusée (401) par la configuration de sécurité
        boolean createur = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_CREATOR".equals(a.getAuthority()));
        if (!createur) {
            throw new NotACreatorException();
        }
        return reviewService.avisRecus(userApi.requireCurrentUserId(auth));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Review create(Authentication auth, @RequestBody ReviewCommand command) {
        return reviewService.creer(userApi.requireCurrentUserId(auth), command);
    }

    @PutMapping("/{reviewId}")
    Review update(Authentication auth, @PathVariable long reviewId, @RequestBody ReviewCommand command) {
        return reviewService.modifier(userApi.requireCurrentUserId(auth), reviewId, command);
    }

    @DeleteMapping("/{reviewId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(Authentication auth, @PathVariable long reviewId) {
        reviewService.supprimer(userApi.requireCurrentUserId(auth), reviewId);
    }
}
