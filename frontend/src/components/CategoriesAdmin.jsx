import { useEffect, useState } from 'react'
import { createCategory, deleteCategory, listAdminCategories, renameCategory } from '../api/admin'
import styles from './CategoriesAdmin.module.css'

const trierParNom = (categories) => [...categories].sort((a, b) => a.name.localeCompare(b.name, 'fr'))

/**
 * Gestion des catégories de prestation (#50, scénario 35) : ajout, renommage, suppression.
 * La suppression d'une catégorie utilisée est permise après avertissement : elle est retirée des
 * créateurs et des prestations qui la portent.
 */
export default function CategoriesAdmin({ token }) {
  const [chargement, setChargement] = useState({ categories: null, erreur: null })
  const [nouveauNom, setNouveauNom] = useState('')
  const [edition, setEdition] = useState(null) // { id, nom }
  const [aSupprimer, setASupprimer] = useState(null) // id en attente de confirmation
  const [occupe, setOccupe] = useState(false)
  const [erreurAction, setErreurAction] = useState(null)

  useEffect(() => {
    let ignore = false
    listAdminCategories(token)
      .then((categories) => {
        if (!ignore) setChargement({ categories: trierParNom(categories), erreur: null })
      })
      .catch((err) => {
        if (!ignore) setChargement({ categories: null, erreur: err?.message ?? 'Impossible de charger les catégories.' })
      })
    return () => {
      ignore = true
    }
  }, [token])

  const { categories, erreur } = chargement

  function majCategories(transformer) {
    setChargement((precedent) => ({ ...precedent, categories: trierParNom(transformer(precedent.categories)) }))
  }

  async function executer(action) {
    setOccupe(true)
    setErreurAction(null)
    try {
      await action()
    } catch (err) {
      setErreurAction(err?.message ?? 'Action impossible.')
    } finally {
      setOccupe(false)
    }
  }

  function ajouter(event) {
    event.preventDefault()
    executer(async () => {
      const creee = await createCategory(nouveauNom, token)
      majCategories((liste) => [...liste, creee])
      setNouveauNom('')
    })
  }

  function enregistrer(event) {
    event.preventDefault()
    executer(async () => {
      const renommee = await renameCategory(edition.id, edition.nom, token)
      majCategories((liste) => liste.map((c) => (c.id === renommee.id ? renommee : c)))
      setEdition(null)
    })
  }

  function supprimer(id) {
    executer(async () => {
      await deleteCategory(id, token)
      majCategories((liste) => liste.filter((c) => c.id !== id))
      setASupprimer(null)
    })
  }

  return (
    <section aria-labelledby="titre-categories" className={styles.section}>
      <h2 id="titre-categories">Catégories de prestation</h2>
      {erreur && <p role="alert" className={styles.erreur}>{erreur}</p>}
      {!categories && !erreur && <p>Chargement…</p>}
      {categories && (
        <>
          <form onSubmit={ajouter} className={styles.ligne}>
            <label htmlFor="nouvelle-categorie">Nouvelle catégorie</label>
            <input
              id="nouvelle-categorie"
              value={nouveauNom}
              maxLength={100}
              onChange={(e) => setNouveauNom(e.target.value)}
            />
            <button type="submit" disabled={occupe || nouveauNom.trim() === ''}>Ajouter</button>
          </form>
          {erreurAction && <p role="alert" className={styles.erreur}>{erreurAction}</p>}
          {categories.length === 0 && <p className={styles.details}>Aucune catégorie.</p>}
          {categories.length > 0 && (
            <ul className={styles.liste} aria-label="Catégories">
              {categories.map((categorie) => (
                <li key={categorie.id}>
                  {edition?.id === categorie.id ? (
                    <form onSubmit={enregistrer} className={styles.ligne}>
                      <input
                        aria-label={`Nouveau nom de ${categorie.name}`}
                        value={edition.nom}
                        maxLength={100}
                        onChange={(e) => setEdition({ id: categorie.id, nom: e.target.value })}
                      />
                      <button type="submit" disabled={occupe || edition.nom.trim() === ''}>Enregistrer</button>
                      <button type="button" onClick={() => setEdition(null)} disabled={occupe}>Annuler</button>
                    </form>
                  ) : aSupprimer === categorie.id ? (
                    <div className={styles.confirmation}>
                      <p>
                        Supprimer « {categorie.name} » ? Elle sera retirée des créateurs et des prestations qui
                        l&apos;utilisent.
                      </p>
                      <div className={styles.ligne}>
                        <button type="button" onClick={() => supprimer(categorie.id)} disabled={occupe}>
                          Confirmer la suppression
                        </button>
                        <button type="button" onClick={() => setASupprimer(null)} disabled={occupe}>Annuler</button>
                      </div>
                    </div>
                  ) : (
                    <div className={styles.ligne}>
                      <span className={styles.nom}>{categorie.name}</span>
                      <button
                        type="button"
                        aria-label={`Renommer ${categorie.name}`}
                        onClick={() => {
                          setASupprimer(null)
                          setEdition({ id: categorie.id, nom: categorie.name })
                        }}
                        disabled={occupe}
                      >
                        Renommer
                      </button>
                      <button
                        type="button"
                        aria-label={`Supprimer ${categorie.name}`}
                        onClick={() => {
                          setEdition(null)
                          setASupprimer(categorie.id)
                        }}
                        disabled={occupe}
                      >
                        Supprimer
                      </button>
                    </div>
                  )}
                </li>
              ))}
            </ul>
          )}
        </>
      )}
    </section>
  )
}
