import { useEffect, useState } from 'react'
import { createReview, deleteReview, getMyReviews, updateReview } from '../api/reviews'
import styles from './AvisClient.module.css'

const DATE = new Intl.DateTimeFormat('fr-BE', { timeZone: 'Europe/Brussels', day: 'numeric', month: 'long', year: 'numeric' })
const NOTES = [5, 4, 3, 2, 1]
const LONGUEUR_MAX = 1000

/** Libellé d'une réservation à partir de la liste de « Mes réservations » : créateur et prestation. */
function libelle(reservations, bookingId) {
  const booking = reservations.find((b) => b.id === bookingId)
  if (!booking) return `Réservation n° ${bookingId}`
  return [booking.creator?.displayName, booking.offering?.name].filter(Boolean).join(' · ')
}

function FormulaireAvis({ initial, enCours, onEnvoyer, onAnnuler, libelleBouton }) {
  const [rating, setRating] = useState(initial?.rating ?? 5)
  const [comment, setComment] = useState(initial?.comment ?? '')

  function envoyer(event) {
    event.preventDefault()
    onEnvoyer({ rating: Number(rating), comment })
  }

  return (
    <form className={styles.formulaire} onSubmit={envoyer}>
      <label>
        Note
        <select value={rating} onChange={(e) => setRating(e.target.value)}>
          {NOTES.map((note) => (
            <option key={note} value={note}>{note} / 5</option>
          ))}
        </select>
      </label>
      <label>
        Votre avis
        <textarea
          value={comment}
          maxLength={LONGUEUR_MAX}
          required
          rows={3}
          onChange={(e) => setComment(e.target.value)}
        />
      </label>
      <div className={styles.boutons}>
        <button type="submit" disabled={enCours || comment.trim() === ''}>{libelleBouton}</button>
        {onAnnuler && <button type="button" onClick={onAnnuler} disabled={enCours}>Annuler</button>}
      </div>
    </form>
  )
}

/**
 * Avis du client (#45, wireframe 09) : « Laisser un avis » sur ses prestations terminées depuis
 * moins de 30 jours, et « Mes avis » à modifier ou supprimer. Affiché sous « Mes réservations »,
 * dont il reçoit la liste pour nommer chaque réservation.
 */
export default function AvisClient({ reservations, token }) {
  // Rechargé après chaque envoi (version), même principe que MesReservations (#34)
  const [version, setVersion] = useState(0)
  const [chargement, setChargement] = useState({ donnees: null, erreur: null })
  const [actionErreur, setActionErreur] = useState(null)
  const [enCours, setEnCours] = useState(false)
  const [enEdition, setEnEdition] = useState(null)
  // Avis dont la suppression attend une confirmation : un clic par erreur ne l'efface pas (revue de #158)
  const [aSupprimer, setASupprimer] = useState(null)

  useEffect(() => {
    let ignore = false
    getMyReviews(token)
      .then((donnees) => {
        if (!ignore) setChargement({ donnees, erreur: null })
      })
      .catch((err) => {
        // La liste précédente reste affichée : un rechargement raté après un envoi raté ne démonte pas
        // le formulaire, et le texte du client n'est pas perdu (revue de #158)
        if (!ignore) {
          setChargement((precedent) => ({
            donnees: precedent.donnees,
            erreur: err?.message ?? 'Impossible de charger vos avis.',
          }))
        }
      })
    return () => {
      ignore = true
    }
  }, [token, version])

  async function executer(action, echec) {
    setActionErreur(null)
    setEnCours(true)
    try {
      await action()
      setEnEdition(null)
      setASupprimer(null)
    } catch (err) {
      setActionErreur(err?.message ?? echec)
    } finally {
      setEnCours(false)
      setVersion((v) => v + 1)
    }
  }

  const { donnees, erreur } = chargement
  if (!donnees && !erreur) return null

  return (
    <div className={styles.avis}>
      {erreur && <p role="alert" className={styles.error}>{erreur}</p>}
      {actionErreur && <p role="alert" className={styles.error}>{actionErreur}</p>}

      {donnees && (
        <>
          <section aria-labelledby="titre-laisser-avis">
            <h2 id="titre-laisser-avis">Laisser un avis</h2>
            {donnees.reviewable.length === 0 ? (
              <p>Aucune prestation terminée à évaluer pour le moment.</p>
            ) : (
              <ul className={styles.liste}>
                {donnees.reviewable.map((item) => (
                  <li key={item.bookingId}>
                    <strong>{libelle(reservations, item.bookingId)}</strong>
                    <span className={styles.details}>
                      Avis possible jusqu&apos;au {DATE.format(new Date(item.reviewDeadline))}
                    </span>
                    <FormulaireAvis
                      enCours={enCours}
                      libelleBouton="Publier l'avis"
                      onEnvoyer={(avis) => executer(
                        () => createReview({ bookingId: item.bookingId, ...avis }, token),
                        "Votre avis n'a pas pu être enregistré.",
                      )}
                    />
                  </li>
                ))}
              </ul>
            )}
          </section>

          <section aria-labelledby="titre-mes-avis">
            <h2 id="titre-mes-avis">Mes avis</h2>
            {donnees.reviews.length === 0 ? (
              <p>Vous n&apos;avez encore laissé aucun avis.</p>
            ) : (
              <ul className={styles.liste}>
                {donnees.reviews.map((review) => (
                  <li key={review.id}>
                    <strong>{libelle(reservations, review.bookingId)}</strong>
                    {enEdition === review.id ? (
                      <FormulaireAvis
                        initial={review}
                        enCours={enCours}
                        libelleBouton="Enregistrer"
                        onAnnuler={() => setEnEdition(null)}
                        onEnvoyer={(avis) => executer(
                          () => updateReview(review.id, avis, token),
                          "Votre avis n'a pas pu être modifié.",
                        )}
                      />
                    ) : (
                      <>
                        <span className={styles.details}>Note : {review.rating} / 5</span>
                        <p className={styles.texte}>{review.comment}</p>
                        {aSupprimer === review.id ? (
                          <div role="group" aria-label="Confirmer la suppression de l'avis">
                            <p className={styles.details}>
                              Supprimer définitivement cet avis ? Une fois le délai de 30 jours passé,
                              vous ne pourrez plus en laisser un nouveau.
                            </p>
                            <div className={styles.boutons}>
                              <button
                                type="button"
                                className="bouton-danger"
                                disabled={enCours}
                                onClick={() => executer(
                                  () => deleteReview(review.id, token),
                                  "Votre avis n'a pas pu être supprimé.",
                                )}
                              >
                                Confirmer la suppression
                              </button>
                              <button type="button" disabled={enCours} onClick={() => setASupprimer(null)}>
                                Annuler
                              </button>
                            </div>
                          </div>
                        ) : (
                          <div className={styles.boutons}>
                            <button
                              type="button"
                              disabled={enCours}
                              onClick={() => {
                                setASupprimer(null)
                                setEnEdition(review.id)
                              }}
                            >
                              Modifier
                            </button>
                            <button type="button" className="bouton-danger" disabled={enCours} onClick={() => setASupprimer(review.id)}>
                              Supprimer
                            </button>
                          </div>
                        )}
                      </>
                    )}
                  </li>
                ))}
              </ul>
            )}
          </section>
        </>
      )}
    </div>
  )
}
