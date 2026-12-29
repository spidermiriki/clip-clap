package be.heh.clipclap.admin.internal;

import be.heh.clipclap.users.UserAccountView;
import be.heh.clipclap.users.UserApi;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Comptes utilisateurs du back-office (#174, scénario 39) : liste, suspension et réactivation. La
 * logique est dans l'API du module users ; le rôle ADMIN est exigé pour tout {@code /api/admin/**}
 * par sa configuration de sécurité.
 */
@RestController
@RequestMapping("/api/admin/users")
class AdminUserController {

    private final UserApi userApi;

    AdminUserController(UserApi userApi) {
        this.userApi = userApi;
    }

    @GetMapping
    List<UserAccountView> list() {
        return userApi.findAccounts();
    }

    @PostMapping("/{id}/suspend")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void suspend(@PathVariable long id) {
        userApi.suspend(id);
    }

    @PostMapping("/{id}/reactivate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reactivate(@PathVariable long id) {
        userApi.reactivate(id);
    }
}
