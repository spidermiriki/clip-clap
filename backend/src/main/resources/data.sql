-- Catégories de départ, insérées seulement si la table est vide : à partir de la v1.0, l'administrateur
-- les gère (#50), et une catégorie supprimée ou renommée ne doit pas réapparaître au redémarrage.
INSERT INTO categories (name)
SELECT v.name
FROM (VALUES
    ('Mariage'),
    ('Événementiel'),
    ('Sport'),
    ('Produit'),
    ('Clip'),
    ('Portrait')
) AS v (name)
WHERE NOT EXISTS (SELECT 1 FROM categories);
