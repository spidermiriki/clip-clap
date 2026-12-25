package be.heh.clipclap.catalog;

public class CategoryNotFoundException extends RuntimeException {

    public CategoryNotFoundException(int id) {
        super("Aucune catégorie n° " + id + ".");
    }
}
