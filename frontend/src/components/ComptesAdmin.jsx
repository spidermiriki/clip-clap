import { useEffect, useState } from 'react'
import { listUsers, reactivateUser, suspendUser } from '../api/admin'
import styles from './ComptesAdmin.module.css'

const DATE = new Intl.DateTimeFormat('fr-BE', { timeZone: 'Europe/Brussels', day: 'numeric', month: 'long', year: 'numeric' })
const ROLES = { CLIENT: 'Client', CREATOR: 'Créateur', ADMIN: 'Administrateur' }

/**
 * Comptes utilisateurs (#174, scénario 39, bloc « Comptes » du wireframe 11) : suspendre un compte,
 * après confirmation, ou le réactiver. Un compte administrateur ne peut pas être suspendu.
 */
export default function ComptesAdmin({ token }) {
  const [chargement, setChargement] = useState({ comptes: null, erreur: null })
  const [aSuspendre, setASuspendre] = useState(null) // id en attente de confirmation
  const [occupe, setOccupe] = useState(false)
  const [erreurAction, setErreurAction] = useState(null)

  useEffect(() => {
    let ignore = false
    listUsers(token)
      .then((comptes) => {
        if (!ignore) setChargement({ comptes, erreur: null })
      })
      .catch((err) => {
        if (!ignore) setChargement({ comptes: null, erreur: err?.message ?? 'Impossible de charger les comptes.' })
      })
    return () => {
      ignore = true
    }
  }, [token])

  const { comptes, erreur } = chargement

  async function changer(compte, suspendre) {
    setOccupe(true)
    setErreurAction(null)
    try {
      await (suspendre ? suspendUser : reactivateUser)(compte.id, token)
      setChargement((precedent) => ({
        ...precedent,
        comptes: precedent.comptes.map((c) => (c.id === compte.id ? { ...c, suspended: suspendre } : c)),
      }))
      setASuspendre(null)
    } catch (err) {
      setErreurAction(err?.message ?? 'Action impossible.')
    } finally {
      setOccupe(false)
    }
  }

  return (
    <section aria-labelledby="titre-comptes" className={styles.section}>
      <h2 id="titre-comptes">Comptes</h2>
      {erreur && <p role="alert" className={styles.erreur}>{erreur}</p>}
      {!comptes && !erreur && <p>Chargement…</p>}
      {erreurAction && <p role="alert" className={styles.erreur}>{erreurAction}</p>}
      {comptes && comptes.length === 0 && <p className={styles.details}>Aucun compte.</p>}
      {comptes && comptes.length > 0 && (
        <ul className={styles.liste} aria-label="Comptes">
          {comptes.map((compte) => (
            <li key={compte.id} className={compte.suspended ? styles.suspendu : undefined}>
              <div className={styles.ligne}>
                <span className={styles.email}>{compte.email}</span>
                <span className={styles.details}>
                  {ROLES[compte.role] ?? compte.role} · inscrit le {DATE.format(new Date(compte.createdAt))}
                </span>
                {compte.suspended && <span className={styles.statut}>Suspendu</span>}
                {compte.role !== 'ADMIN' && !compte.suspended && aSuspendre !== compte.id && (
                  <button type="button" aria-label={`Suspendre ${compte.email}`} disabled={occupe}
                    onClick={() => setASuspendre(compte.id)}>
                    Suspendre
                  </button>
                )}
                {compte.role !== 'ADMIN' && compte.suspended && (
                  <button type="button" aria-label={`Réactiver ${compte.email}`} disabled={occupe}
                    onClick={() => changer(compte, false)}>
                    Réactiver
                  </button>
                )}
              </div>
              {aSuspendre === compte.id && (
                <div className={styles.confirmation}>
                  <p>
                    Suspendre {compte.email} ? Cette personne ne pourra plus utiliser Clic &amp; Clap
                    {compte.role === 'CREATOR' ? ', et son profil disparaîtra de la galerie' : ''}. Ses données
                    sont conservées et le compte peut être réactivé.
                  </p>
                  <div className={styles.ligne}>
                    <button type="button" disabled={occupe} onClick={() => changer(compte, true)}>
                      Confirmer la suspension
                    </button>
                    <button type="button" disabled={occupe} onClick={() => setASuspendre(null)}>Annuler</button>
                  </div>
                </div>
              )}
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
