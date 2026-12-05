import { useEffect, useState } from 'react'
import { useAuth } from 'react-oidc-context'
import { getClientBookings } from '../api/clientBookings'
import { formatCreneau, formatPrix, STATUTS_RESERVATION } from '../format'
import styles from './MesReservations.module.css'

// Mes réservations (wireframe 09, #34) : suivi des statuts, pas d'annulation ni d'avis (#35, v0.3)
export default function MesReservations() {
  const { user } = useAuth()
  const token = user?.access_token ?? null

  const [chargement, setChargement] = useState({ donnees: null, erreur: null })
  const [filtre, setFiltre] = useState('TOUS')

  useEffect(() => {
    let ignore = false
    getClientBookings(token)
      .then((donnees) => {
        if (!ignore) setChargement({ donnees, erreur: null })
      })
      .catch((err) => {
        if (!ignore) {
          setChargement({ donnees: null, erreur: err?.message ?? 'Impossible de charger vos réservations.' })
        }
      })
    return () => {
      ignore = true
    }
  }, [token])

  const { donnees, erreur } = chargement

  if (!donnees && !erreur) {
    return <main className={styles.container}><p>Chargement…</p></main>
  }

  const reservations = (donnees ?? []).filter((b) => filtre === 'TOUS' || b.status === filtre)

  return (
    <main className={styles.container}>
      <h1>Mes réservations</h1>
      {erreur && <p role="alert" className={styles.error}>{erreur}</p>}

      {donnees && (
        <>
          <label className={styles.filtre}>
            Filtrer par statut
            <select value={filtre} onChange={(e) => setFiltre(e.target.value)}>
              <option value="TOUS">Tous les statuts</option>
              {Object.entries(STATUTS_RESERVATION).map(([valeur, libelle]) => (
                <option key={valeur} value={valeur}>{libelle}</option>
              ))}
            </select>
          </label>

          {reservations.length === 0 ? (
            <p>
              {donnees.length === 0
                ? "Vous n'avez encore fait aucune réservation."
                : 'Aucune réservation avec ce statut.'}
            </p>
          ) : (
            <ul className={styles.reservations}>
              {reservations.map((booking) => (
                <li key={booking.id}>
                  <div>
                    <strong>{booking.creator?.displayName ?? 'Créateur inconnu'}</strong>
                    <span className={styles.details}>
                      {booking.offering?.name ?? 'Prestation supprimée'}
                    </span>
                    <span className={styles.details}>
                      {booking.slot ? formatCreneau(booking.slot.start, booking.slot.end) : 'Créneau supprimé'}
                    </span>
                    <span className={styles.details}>Total : {formatPrix(booking.totalPrice)}</span>
                    {booking.refusalMessage && (
                      <span className={styles.details}>Message du créateur : {booking.refusalMessage}</span>
                    )}
                  </div>
                  <span className={styles.statut}>{STATUTS_RESERVATION[booking.status] ?? booking.status}</span>
                </li>
              ))}
            </ul>
          )}
        </>
      )}
    </main>
  )
}
