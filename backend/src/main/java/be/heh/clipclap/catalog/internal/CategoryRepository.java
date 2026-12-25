package be.heh.clipclap.catalog.internal;

import be.heh.clipclap.catalog.Category;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
class CategoryRepository {

	private final JdbcClient jdbc;

	CategoryRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	List<Category> findAll() {
		return jdbc.sql("SELECT id, name FROM categories ORDER BY name")
				.query(Category.class)
				.list();
	}

	/** Une autre catégorie porte-t-elle déjà ce nom, sans tenir compte de la casse ? */
	boolean nameTaken(String name, Integer exceptId) {
		String sql = "SELECT COUNT(*) FROM categories WHERE lower(name) = lower(:name)";
		var requete = exceptId == null
				? jdbc.sql(sql).param("name", name)
				: jdbc.sql(sql + " AND id <> :exceptId").param("name", name).param("exceptId", exceptId);
		return requete.query(Long.class).single() > 0;
	}

	Category create(String name) {
		return jdbc.sql("INSERT INTO categories (name) VALUES (:name) RETURNING id, name")
				.param("name", name)
				.query(Category.class)
				.single();
	}

	Optional<Category> rename(int id, String name) {
		return jdbc.sql("UPDATE categories SET name = :name WHERE id = :id RETURNING id, name")
				.param("id", id)
				.param("name", name)
				.query(Category.class)
				.optional();
	}

	boolean delete(int id) {
		return jdbc.sql("DELETE FROM categories WHERE id = :id").param("id", id).update() == 1;
	}
}
