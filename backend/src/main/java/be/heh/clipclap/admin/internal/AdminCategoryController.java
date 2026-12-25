package be.heh.clipclap.admin.internal;

import be.heh.clipclap.catalog.Category;
import be.heh.clipclap.catalog.CategoryService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Gestion des catégories de prestation (#50, scénario 35). Le rôle ADMIN est exigé pour tout
 * {@code /api/admin/**} par la configuration de sécurité du module users.
 */
@RestController
@RequestMapping("/api/admin/categories")
class AdminCategoryController {

    record CategoryName(String name) {}

    private final CategoryService categoryService;

    AdminCategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @GetMapping
    List<Category> list() {
        return categoryService.findAll();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Category create(@RequestBody(required = false) CategoryName body) {
        return categoryService.create(body == null ? null : body.name());
    }

    @PutMapping("/{id}")
    Category rename(@PathVariable int id, @RequestBody(required = false) CategoryName body) {
        return categoryService.rename(id, body == null ? null : body.name());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable int id) {
        categoryService.delete(id);
    }
}
