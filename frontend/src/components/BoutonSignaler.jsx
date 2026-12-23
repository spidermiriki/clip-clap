import { useState } from 'react'
import { createReport } from '../api/reports'
import styles from './BoutonSignaler.module.css'

const MOTIF_MAX = 500

/**
 * Bouton « Signaler » d'un média ou d'un avis (#46) : un motif facultatif, puis « Signalé ».
 * Un contenu déjà signalé par la même personne (409) est aussi affiché comme signalé.
 */
export default function BoutonSignaler({ targetType, targetId, libelle, token }) {
  const [ouvert, setOuvert] = useState(false)
  const [motif, setMotif] = useState('')
  const [enCours, setEnCours] = useState(false)
  const [etat, setEtat] = useState(null)
  const [erreur, setErreur] = useState(null)

  async function envoyer(event) {
    event.preventDefault()
    setErreur(null)
    setEnCours(true)
    try {
      await createReport({ targetType, targetId, reason: motif.trim() || null }, token)
      setEtat('Signalé, merci.')
      setOuvert(false)
    } catch (err) {
      if (err?.status === 409) {
        setEtat('Vous avez déjà signalé ce contenu.')
        setOuvert(false)
      } else {
        setErreur(err?.message ?? "Le signalement n'a pas pu être envoyé.")
      }
    } finally {
      setEnCours(false)
    }
  }

  if (etat) return <p role="status" className={styles.etat}>{etat}</p>

  if (!ouvert) {
    return (
      <button type="button" className={styles.bouton} onClick={() => setOuvert(true)} aria-label={`Signaler ${libelle}`}>
        Signaler
      </button>
    )
  }

  return (
    <form className={styles.formulaire} onSubmit={envoyer}>
      <label>
        Motif (facultatif)
        <textarea value={motif} maxLength={MOTIF_MAX} rows={2} onChange={(e) => setMotif(e.target.value)} />
      </label>
      {erreur && <p role="alert" className={styles.erreur}>{erreur}</p>}
      <div className={styles.boutons}>
        <button type="submit" disabled={enCours}>Envoyer le signalement</button>
        <button type="button" disabled={enCours} onClick={() => setOuvert(false)}>Annuler</button>
      </div>
    </form>
  )
}
