package be.heh.clipclap.catalog;

public class CategoryNameTakenException extends RuntimeException {

    public CategoryNameTakenException(String name) {
        super("Une catégorie « " + name + " » existe déjà.");
    }
}
