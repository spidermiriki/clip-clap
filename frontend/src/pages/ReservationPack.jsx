import { useEffect, useState } from 'react'
import { useParams } from 'react-router-dom'
import { useAuth } from 'react-oidc-context'
import LienRetour from '../components/LienRetour.jsx'
import { getCreatorProfile } from '../api/catalog'
import { getAvailableSlots } from '../api/availability'
import { createBookingPack } from '../api/bookings'
import { totalPack } from '../promoPack'
import { formatCreneau, formatDuree, formatPrix } from '../format'
import styles from './ReservationPack.module.css'

// Réservation multiple en pack chez un créateur (wireframe 06, #41) : plusieurs créneaux de la
// même prestation en une seule demande. Total et promo dégressive (5 % / 10 %) : #43.
export default function ReservationPack() {
  const { userId } = useParams()
  const { user } = useAuth()
  const token = user?.access_token ?? null

  const [profile, setProfile] = useState(null)
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState(null)

  const [offeringId, setOfferingId] = useState('')
  const [date, setDate] = useState('')
  // Liste rangée avec la recherche (créateur, prestation, date) qui l'a produite (#138)
  const [creneaux, setCreneaux] = useState({ recherche: null, liste: [] })
  const [optionIds, setOptionIds] = useState(new Set())
  // Map plutôt que Set : garde le créneau (horaires) affiché dans « Créneaux choisis », pas que son id
  const [selection, setSelection] = useState(new Map())

  const [envoi, setEnvoi] = useState(false)
  const [error, setError] = useState(null)
  const [pack, setPack] = useState(null)

  useEffect(() => {
    let ignore = false
    getCreatorProfile(userId)
      .then((result) => {
        if (!ignore) setProfile(result)
      })
      .catch((err) => {
        if (!ignore) {
          setLoadError(err?.status === 404
            ? "Ce créateur n'existe pas ou n'est plus visible."
            : 'Impossible de charger ce profil.')
        }
      })
      .finally(() => {
        if (!ignore) setLoading(false)
      })
    return () => {
      ignore = true
    }
  }, [userId])

  const offering = profile?.offerings?.find((o) => String(o.id) === offeringId) ?? null

  // Calculés au rendu : dès que la prestation ou la date change, l'ancienne liste ne correspond
  // plus à la recherche et disparaît, sans remise à zéro dans l'effet (#138)
  const recherche = offeringId && date ? `${userId}|${offeringId}|${date}` : null
  const aJour = creneaux.recherche === recherche
  const slots = aJour ? creneaux.liste : []
  const slotsLoading = recherche !== null && !aJour

  // Nouvelle liste à chaque changement de prestation ou de date, et à chaque nouveau jeton
  useEffect(() => {
    if (!recherche) return
    let ignore = false
    getAvailableSlots(userId, date, offeringId, token)
      .then((liste) => {
        if (!ignore) setCreneaux({ recherche, liste })
      })
      .catch(() => {
        if (!ignore) setCreneaux({ recherche, liste: [] })
      })
    return () => {
      ignore = true
    }
  }, [recherche, userId, offeringId, date, token])

  // Changer de prestation vide la sélection : les créneaux choisis la concernaient
  function changerPrestation(id) {
    setOfferingId(id)
    setSelection(new Map())
    setOptionIds(new Set())
  }

  function toggleOption(id) {
    setOptionIds((prev) => {
      const next = new Set(prev)
      if (next.has(id)) next.delete(id)
      else next.add(id)
      return next
    })
  }

  function ajouterCreneau(slot) {
    setSelection((prev) => {
      const next = new Map(prev)
      next.set(slot.id, slot)
      return next
    })
  }

  function retirerCreneau(slotId) {
    setSelection((prev) => {
      const next = new Map(prev)
      next.delete(slotId)
      return next
    })
  }

  const prixParCreneau = offering
    ? offering.options
        .filter((o) => optionIds.has(o.id))
        .reduce((somme, o) => somme + Number(o.extraPrice), Number(offering.basePrice))
    : 0
  const { pourcentage, sousTotal, remise, total } = totalPack(prixParCreneau, selection.size)

  async function envoyer(e) {
    e.preventDefault()
    setError(null)
    setEnvoi(true)
    try {
      const cree = await createBookingPack(
        { offeringId: Number(offeringId), slotIds: [...selection.keys()], optionIds: [...optionIds] },
        token,
      )
      setPack(cree)
    } catch (err) {
      setError(err?.message ?? "Impossible d'envoyer le pack de réservations.")
    } finally {
      setEnvoi(false)
    }
  }

  if (loading) return <main className={styles.container}><p>Chargement…</p></main>

  if (loadError) {
    return (
      <main className={styles.container}>
        <p role="alert" className={styles.error}>{loadError}</p>
        <LienRetour to="/">Retour à la galerie</LienRetour>
      </main>
    )
  }

  if (pack) {
    return (
      <main className={styles.container}>
        <h1>Réserver un pack chez {profile.displayName}</h1>
        <p className="statut" data-statut="EN_ATTENTE">Statut : En attente</p>
        <p>
          Votre demande de {pack.length} créneaux a été envoyée à {profile.displayName}. Vous serez
          informé·e dès qu&apos;elle sera traitée.
        </p>
        <LienRetour to={`/createurs/${userId}`}>Retour au profil</LienRetour>
      </main>
    )
  }

  return (
    <main className={styles.container}>
      <LienRetour to={`/createurs/${userId}/reserver`}>Retour à la réservation simple</LienRetour>
      <h1>Réserver un pack chez {profile.displayName}</h1>
      {error && <p role="alert" className={styles.error}>{error}</p>}

      <form onSubmit={envoyer} className={styles.formulaire}>
        <section aria-labelledby="titre-prestation">
          <h2 id="titre-prestation">Choix de la prestation</h2>
          <select required value={offeringId} onChange={(e) => changerPrestation(e.target.value)}>
            <option value="" disabled>Choisissez une prestation</option>
            {profile.offerings?.map((o) => (
              <option key={o.id} value={o.id}>
                {o.name} — {formatDuree(o.durationMinutes)} — {formatPrix(o.basePrice)}
              </option>
            ))}
          </select>
        </section>

        {offering && (
          <>
            <section aria-labelledby="titre-creneau">
              <h2 id="titre-creneau">Calendrier : sélection de plusieurs créneaux</h2>
              <label>
                Date
                <input type="date" value={date} onChange={(e) => setDate(e.target.value)} />
              </label>
              {slotsLoading && <p>Chargement des créneaux…</p>}
              {!slotsLoading && date && slots.length === 0 && (
                <p className={styles.vide}>Aucun créneau disponible ce jour-là.</p>
              )}
              {slots.length > 0 && (
                <ul className={styles.creneaux} aria-label="Créneaux disponibles">
                  {slots.map((slot) => (
                    <li key={slot.id}>
                      <button
                        type="button"
                        aria-pressed={selection.has(slot.id)}
                        className={selection.has(slot.id) ? styles.creneauChoisi : undefined}
                        disabled={selection.has(slot.id)}
                        onClick={() => ajouterCreneau(slot)}
                      >
                        {formatCreneau(slot.start, slot.end)}
                      </button>
                    </li>
                  ))}
                </ul>
              )}
            </section>

            <section aria-labelledby="titre-choisis">
              <h2 id="titre-choisis">Créneaux choisis</h2>
              {selection.size === 0 ? (
                <p className={styles.vide}>Aucun créneau choisi pour l&apos;instant.</p>
              ) : (
                <ul className={styles.choisis}>
                  {[...selection.values()].map((slot) => (
                    <li key={slot.id}>
                      <span>{formatCreneau(slot.start, slot.end)}</span>
                      <button type="button" onClick={() => retirerCreneau(slot.id)}>Retirer</button>
                    </li>
                  ))}
                </ul>
              )}
            </section>

            {offering.options.length > 0 && (
              <section aria-labelledby="titre-options">
                <h2 id="titre-options">Options payantes</h2>
                <ul className={styles.options}>
                  {offering.options.map((o) => (
                    <li key={o.id}>
                      <label>
                        <input type="checkbox" checked={optionIds.has(o.id)} onChange={() => toggleOption(o.id)} />
                        {o.name} : + {formatPrix(o.extraPrice)}
                      </label>
                    </li>
                  ))}
                </ul>
              </section>
            )}
          </>
        )}

        <section aria-labelledby="titre-recap" className={styles.recap}>
          <h2 id="titre-recap">Récapitulatif</h2>
          {pourcentage > 0 && (
            <ul className={styles.detail} aria-label="Détail du prix">
              <li>Sous-total : {formatPrix(sousTotal)}</li>
              <li>Réduction pack ({pourcentage} %) : − {formatPrix(remise)}</li>
            </ul>
          )}
          <p className={styles.total}>
            {selection.size} créneau{selection.size > 1 ? 'x' : ''} — Total : {formatPrix(total)}
          </p>
          <p className={styles.info}>
            5 % de réduction dès 2 créneaux, 10 % dès 4. Montant indicatif, aucun paiement en ligne.
          </p>
          <button type="submit" disabled={selection.size < 2 || envoi}>Envoyer le pack</button>
        </section>
      </form>
    </main>
  )
}
