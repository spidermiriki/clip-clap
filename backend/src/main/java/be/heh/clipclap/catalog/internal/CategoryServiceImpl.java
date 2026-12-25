package be.heh.clipclap.catalog.internal;

import be.heh.clipclap.catalog.Category;
import be.heh.clipclap.catalog.CategoryNameTakenException;
import be.heh.clipclap.catalog.CategoryNotFoundException;
import be.heh.clipclap.catalog.CategoryService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
class CategoryServiceImpl implements CategoryService {

	static final int NOM_MAX = 100;

	private final CategoryRepository categories;

	CategoryServiceImpl(CategoryRepository categories) {
		this.categories = categories;
	}

	@Override
	@Transactional(readOnly = true)
	public List<Category> findAll() {
		return categories.findAll();
	}

	@Override
	@Transactional
	public Category create(String name) {
		String nom = validerNom(name);
		if (categories.nameTaken(nom, null)) {
			throw new CategoryNameTakenException(nom);
		}
		try {
			return categories.create(nom);
		} catch (DuplicateKeyException e) {
			// Deux créations simultanées : l'index unique sur lower(name) ne garde que la première
			throw new CategoryNameTakenException(nom);
		}
	}

	@Override
	@Transactional
	public Category rename(int id, String name) {
		String nom = validerNom(name);
		if (categories.nameTaken(nom, id)) {
			throw new CategoryNameTakenException(nom);
		}
		try {
			return categories.rename(id, nom).orElseThrow(() -> new CategoryNotFoundException(id));
		} catch (DuplicateKeyException e) {
			throw new CategoryNameTakenException(nom);
		}
	}

	@Override
	@Transactional
	public void delete(int id) {
		if (!categories.delete(id)) {
			throw new CategoryNotFoundException(id);
		}
	}

	private static String validerNom(String name) {
		String nom = name == null ? "" : name.strip();
		if (nom.isEmpty()) {
			throw new IllegalArgumentException("Le nom de la catégorie est obligatoire");
		}
		if (nom.length() > NOM_MAX) {
			throw new IllegalArgumentException("Le nom de la catégorie ne doit pas dépasser " + NOM_MAX + " caractères");
		}
		return nom;
	}
}
