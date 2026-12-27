import { useEffect, useState } from 'react'
import { useAuth } from 'react-oidc-context'
import { cancelBooking, getClientBookings } from '../api/clientBookings'
import AvisClient from '../components/AvisClient'
import { formatCreneau, formatPrix, STATUTS_RESERVATION } from '../format'
import styles from './MesReservations.module.css'

// Mes réservations (wireframe 09, #34) : suivi des statuts, annulation par le client (#35)
export default function MesReservations() {
  const { user } = useAuth()
  const token = user?.access_token ?? null

  // Rechargé après chaque annulation (version), même principe que TableauDeBord (#32)
  const [version, setVersion] = useState(0)
  const [chargement, setChargement] = useState({ donnees: null, erreur: null })
  const [filtre, setFiltre] = useState('TOUS')

  const [actionErreur, setActionErreur] = useState(null)
  const [enCours, setEnCours] = useState(null)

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
  }, [token, version])

  async function annuler(bookingId) {
    setActionErreur(null)
    setEnCours(bookingId)
    try {
      await cancelBooking(bookingId, token)
    } catch (err) {
      setActionErreur(err?.message ?? "L'annulation n'a pas pu être enregistrée.")
    } finally {
      setEnCours(null)
      setVersion((v) => v + 1)
    }
  }

  const { donnees, erreur } = chargement

  if (!donnees && !erreur) {
    return <main className={styles.container}><p>Chargement…</p></main>
  }

  const reservations = (donnees ?? []).filter((b) => filtre === 'TOUS' || b.status === filtre)

  return (
    <main className={styles.container}>
      <h1>Mes réservations</h1>
      {erreur && <p role="alert" className={styles.error}>{erreur}</p>}
      {actionErreur && <p role="alert" className={styles.error}>{actionErreur}</p>}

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
                <li key={booking.id} data-effet="lumiere">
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
                    {booking.status === 'ANNULEE' && booking.lateCancellation && (
                      <span className={styles.details}>Annulation tardive (moins de 48 h avant le créneau)</span>
                    )}
                  </div>
                  <div className={styles.actions}>
                    <span className="statut" data-statut={booking.status}>{STATUTS_RESERVATION[booking.status] ?? booking.status}</span>
                    {(booking.status === 'EN_ATTENTE' || booking.status === 'CONFIRMEE') && (
                      <button type="button" className="bouton-danger" disabled={enCours !== null} onClick={() => annuler(booking.id)}>
                        Annuler
                      </button>
                    )}
                  </div>
                </li>
              ))}
            </ul>
          )}
          <AvisClient reservations={donnees} token={token} />
        </>
      )}
    </main>
  )
}
