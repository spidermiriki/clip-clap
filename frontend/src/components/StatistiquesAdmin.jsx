import { useEffect, useState } from 'react'
import { getAdminStats } from '../api/admin'
import { STATUTS_RESERVATION } from '../format'
import styles from './StatistiquesAdmin.module.css'

const ROLES = { CLIENT: 'Clients', CREATOR: 'Créateurs', ADMIN: 'Administrateurs' }
const VALIDATIONS = { VALIDATED: 'Validés', PENDING: 'En attente', REJECTED: 'Refusés' }

function Bloc({ titre, libelles, valeurs, children }) {
  return (
    <div className={styles.bloc}>
      <h3>{titre}</h3>
      <dl aria-label={titre}>
        {Object.entries(libelles).map(([cle, libelle]) => (
          <div key={cle} className={styles.ligne}>
            <dt>{libelle}</dt>
            <dd>{valeurs[cle] ?? 0}</dd>
          </div>
        ))}
      </dl>
      {children}
    </div>
  )
}

/**
 * Statistiques de la plateforme (#52, wireframe 11) : comptes par rôle, réservations par statut
 * (un pack compte une réservation par créneau), créateurs par statut de validation.
 */
export default function StatistiquesAdmin({ token }) {
  const [chargement, setChargement] = useState({ stats: null, erreur: null })

  useEffect(() => {
    let ignore = false
    getAdminStats(token)
      .then((stats) => {
        if (!ignore) setChargement({ stats, erreur: null })
      })
      .catch((err) => {
        if (!ignore) setChargement({ stats: null, erreur: err?.message ?? 'Impossible de charger les statistiques.' })
      })
    return () => {
      ignore = true
    }
  }, [token])

  const { stats, erreur } = chargement

  return (
    <section aria-labelledby="titre-statistiques" className={styles.section}>
      <h2 id="titre-statistiques">Statistiques</h2>
      {erreur && <p role="alert" className={styles.erreur}>{erreur}</p>}
      {!stats && !erreur && <p>Chargement…</p>}
      {stats && (
        <div className={styles.grille}>
          <Bloc titre="Utilisateurs par rôle" libelles={ROLES} valeurs={stats.usersByRole}>
            <p className={styles.details}>
              dont {stats.suspendedUsers} compte{stats.suspendedUsers > 1 ? 's' : ''} suspendu{stats.suspendedUsers > 1 ? 's' : ''}
            </p>
          </Bloc>
          <Bloc titre="Créateurs" libelles={VALIDATIONS} valeurs={stats.creatorsByValidation} />
          <Bloc titre="Réservations par statut" libelles={STATUTS_RESERVATION} valeurs={stats.bookingsByStatus}>
            <p className={styles.details}>Une réservation multiple compte une réservation par créneau.</p>
          </Bloc>
        </div>
      )}
    </section>
  )
}
