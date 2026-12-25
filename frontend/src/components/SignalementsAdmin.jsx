import { useEffect, useState } from 'react'
import { deleteReportedContent, dismissReports, listReportedContents } from '../api/reports'
import styles from './SignalementsAdmin.module.css'

const DATE = new Intl.DateTimeFormat('fr-BE', { timeZone: 'Europe/Brussels', day: 'numeric', month: 'long', year: 'numeric' })
const TYPES = { PHOTO: 'Photo', VIDEO: 'Vidéo' }

const cle = (contenu) => `${contenu.targetType}-${contenu.targetId}`
const nom = (contenu) => (contenu.targetType === 'REVIEW' ? "L'avis" : 'Le média')

function Apercu({ contenu }) {
  if (contenu.preview == null) return <p className={styles.details}>Contenu supprimé depuis le signalement.</p>
  if (contenu.targetType === 'REVIEW') return <blockquote className={styles.avis}>{contenu.preview}</blockquote>
  if (contenu.mediaType === 'VIDEO') {
    return <a href={contenu.preview} target="_blank" rel="noreferrer">Ouvrir la vidéo</a>
  }
  return <img src={contenu.preview} alt={`Média signalé n° ${contenu.targetId}`} className={styles.miniature} />
}

/**
 * Contenus signalés (#46, scénario 32), sans l'identité de ceux qui ont signalé, et leur traitement
 * (#48, scénarios 33 et 34) : supprimer le contenu, après confirmation, ou lever le signalement.
 * Un contenu traité disparaît de la liste.
 */
export default function SignalementsAdmin({ token }) {
  const [chargement, setChargement] = useState({ donnees: null, erreur: null })
  // Contenu dont la suppression attend une confirmation, et contenu en cours de traitement (pas de double envoi)
  const [aSupprimer, setASupprimer] = useState(null)
  const [enCours, setEnCours] = useState(null)
  const [message, setMessage] = useState(null)
  const [actionErreur, setActionErreur] = useState(null)

  useEffect(() => {
    let ignore = false
    listReportedContents(token)
      .then((donnees) => {
        if (!ignore) setChargement({ donnees, erreur: null })
      })
      .catch((err) => {
        if (!ignore) setChargement({ donnees: null, erreur: err?.message ?? 'Impossible de charger les contenus signalés.' })
      })
    return () => {
      ignore = true
    }
  }, [token])

  async function traiter(contenu, action, confirmation) {
    setActionErreur(null)
    setMessage(null)
    setEnCours(cle(contenu))
    try {
      await action(contenu.targetType, contenu.targetId, token)
      setChargement((precedent) => ({
        ...precedent,
        donnees: precedent.donnees.filter((c) => cle(c) !== cle(contenu)),
      }))
      setASupprimer(null)
      setMessage(confirmation)
    } catch (err) {
      setActionErreur(err?.message ?? "Le signalement n'a pas pu être traité.")
    } finally {
      setEnCours(null)
    }
  }

  const { donnees, erreur } = chargement

  return (
    <section aria-labelledby="titre-signalements" className={styles.section}>
      <h2 id="titre-signalements">Contenus signalés</h2>
      {erreur && <p role="alert" className={styles.erreur}>{erreur}</p>}
      {actionErreur && <p role="alert" className={styles.erreur}>{actionErreur}</p>}
      {message && <p role="status" className={styles.details}>{message}</p>}
      {!donnees && !erreur && <p>Chargement…</p>}
      {donnees && donnees.length === 0 && <p className={styles.details}>Aucun contenu signalé.</p>}
      {donnees && donnees.length > 0 && (
        <ul className={styles.liste} aria-label="Contenus signalés">
          {donnees.map((contenu) => (
            <li key={cle(contenu)}>
              <strong>
                {contenu.targetType === 'REVIEW' ? 'Avis' : TYPES[contenu.mediaType] ?? 'Média'}
                {' · '}
                {contenu.reportCount} signalement{contenu.reportCount > 1 ? 's' : ''}
              </strong>
              <span className={styles.details}>Dernier signalement le {DATE.format(new Date(contenu.lastReportedAt))}</span>
              <Apercu contenu={contenu} />
              {contenu.reasons.length > 0 && (
                <ul className={styles.motifs} aria-label="Motifs">
                  {contenu.reasons.map((motif, index) => <li key={index}>{motif}</li>)}
                </ul>
              )}
              {aSupprimer === cle(contenu) ? (
                <div role="group" aria-label={`Confirmer la suppression du contenu n° ${contenu.targetId}`}>
                  <p className={styles.details}>
                    Supprimer définitivement ce contenu ? Il disparaîtra de la plateforme.
                  </p>
                  <div className={styles.boutons}>
                    <button
                      type="button"
                      disabled={enCours !== null}
                      onClick={() => traiter(contenu, deleteReportedContent, `${nom(contenu)} n° ${contenu.targetId} a été supprimé.`)}
                    >
                      Confirmer la suppression
                    </button>
                    <button type="button" disabled={enCours !== null} onClick={() => setASupprimer(null)}>
                      Annuler
                    </button>
                  </div>
                </div>
              ) : (
                <div className={styles.boutons}>
                  <button
                    type="button"
                    disabled={enCours !== null}
                    onClick={() => setASupprimer(cle(contenu))}
                    aria-label={`Supprimer le contenu n° ${contenu.targetId}`}
                  >
                    Supprimer le contenu
                  </button>
                  <button
                    type="button"
                    disabled={enCours !== null}
                    onClick={() => traiter(contenu, dismissReports, `Signalement levé : ${nom(contenu).toLowerCase()} n° ${contenu.targetId} est conservé.`)}
                    aria-label={`Lever le signalement du contenu n° ${contenu.targetId}`}
                  >
                    Lever le signalement
                  </button>
                </div>
              )}
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
