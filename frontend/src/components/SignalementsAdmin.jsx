import { useEffect, useState } from 'react'
import { listReportedContents } from '../api/reports'
import styles from './SignalementsAdmin.module.css'

const DATE = new Intl.DateTimeFormat('fr-BE', { timeZone: 'Europe/Brussels', day: 'numeric', month: 'long', year: 'numeric' })
const TYPES = { PHOTO: 'Photo', VIDEO: 'Vidéo' }

function Apercu({ contenu }) {
  if (contenu.preview == null) return <p className={styles.details}>Contenu supprimé depuis le signalement.</p>
  if (contenu.targetType === 'REVIEW') return <blockquote className={styles.avis}>{contenu.preview}</blockquote>
  if (contenu.mediaType === 'VIDEO') {
    return <a href={contenu.preview} target="_blank" rel="noreferrer">Ouvrir la vidéo</a>
  }
  return <img src={contenu.preview} alt={`Média signalé n° ${contenu.targetId}`} className={styles.miniature} />
}

/**
 * Contenus signalés (#46, scénario 32), en lecture seule : leur traitement (suppression, levée du
 * signalement) est prévu en v1.0. Sans l'identité de ceux qui ont signalé.
 */
export default function SignalementsAdmin({ token }) {
  const [chargement, setChargement] = useState({ donnees: null, erreur: null })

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

  const { donnees, erreur } = chargement

  return (
    <section aria-labelledby="titre-signalements" className={styles.section}>
      <h2 id="titre-signalements">Contenus signalés</h2>
      {erreur && <p role="alert" className={styles.erreur}>{erreur}</p>}
      {!donnees && !erreur && <p>Chargement…</p>}
      {donnees && donnees.length === 0 && <p className={styles.details}>Aucun contenu signalé.</p>}
      {donnees && donnees.length > 0 && (
        <ul className={styles.liste} aria-label="Contenus signalés">
          {donnees.map((contenu) => (
            <li key={`${contenu.targetType}-${contenu.targetId}`}>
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
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
