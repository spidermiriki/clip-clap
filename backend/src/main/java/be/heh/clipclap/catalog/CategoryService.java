package be.heh.clipclap.catalog;

import java.util.List;

/**
 * Gestion des catégories de prestation par l'administrateur (#50), utilisée par le module admin.
 * Une catégorie créée ou renommée apparaît aussitôt dans les filtres de la galerie et dans les
 * formulaires, qui lisent {@code GET /api/catalog/categories}.
 */
public interface CategoryService {

    /** Toutes les catégories, par ordre alphabétique. */
    List<Category> findAll();

    /**
     * @throws IllegalArgumentException    si le nom est vide ou dépasse 100 caractères
     * @throws CategoryNameTakenException  si une catégorie porte déjà ce nom, sans tenir compte de la casse
     */
    Category create(String name);

    /**
     * @throws CategoryNotFoundException   si la catégorie n'existe pas
     * @throws IllegalArgumentException    si le nom est vide ou dépasse 100 caractères
     * @throws CategoryNameTakenException  si une autre catégorie porte déjà ce nom, sans tenir compte de la casse
     */
    Category rename(int id, String name);

    /**
     * Supprime la catégorie, même utilisée : elle est retirée des créateurs qui l'avaient choisie et
     * des prestations qui la portaient (contraintes {@code ON DELETE} du schéma).
     *
     * @throws CategoryNotFoundException si la catégorie n'existe pas
     */
    void delete(int id);
}
