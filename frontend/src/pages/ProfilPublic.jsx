import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useAuth } from 'react-oidc-context'
import LienRetour from '../components/LienRetour.jsx'
import { getCategories, getCreatorProfile } from '../api/catalog'
import { getMyProfile } from '../api/creators'
import { roleFromProfile } from '../auth/role'
import Badges from '../components/Badges'
import BoutonSignaler from '../components/BoutonSignaler'
import { formatDuree, formatPrix } from '../format'
import styles from './ProfilPublic.module.css'

const DATE_AVIS = new Intl.DateTimeFormat('fr-BE', { timeZone: 'Europe/Brussels', day: 'numeric', month: 'long', year: 'numeric' })
const NOTE = new Intl.NumberFormat('fr-BE', { maximumFractionDigits: 1 })

// Profil public d'un créateur (wireframe 04, #17), ses prestations (#27), ses albums (#15) et ses avis (#45)
export default function ProfilPublic() {
  const { userId } = useParams()
  const auth = useAuth()
  // Un nouvel objet à chaque demande : « Réessayer » relance le chargement
  const [request, setRequest] = useState({ userId })
  const [profile, setProfile] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)
  // Noms des catégories de prestation (#123) : facultatifs, le profil s'affiche sans eux
  const [categories, setCategories] = useState([])
  // Identifiant du créateur connecté, pour masquer « Réserver » sur son propre profil (#29). Rangé
  // avec le compte (sub) qui l'a obtenu : sans rôle créateur ou avec un autre compte, il vaut null au
  // rendu, sans remise à zéro dans l'effet (#138). Le sub ne change pas quand le jeton est renouvelé :
  // « Réserver » ne réapparaît pas pendant le rechargement (revue de #168)
  const token = auth.user?.access_token ?? null
  const compte = auth.user?.profile?.sub ?? null
  const estCreateur = roleFromProfile(auth.user?.profile) === 'CREATOR'
  const [ownUserIdPour, setOwnUserIdPour] = useState(null)
  const ownUserId = estCreateur && ownUserIdPour?.compte === compte ? ownUserIdPour.userId : null

  if (request.userId !== userId) {
    // Navigation d'un profil à un autre : on repart de zéro pendant le rendu, sans effet en cascade
    setRequest({ userId })
    setProfile(null)
    setLoading(true)
    setError(null)
  }

  useEffect(() => {
    getCategories().then(setCategories).catch(() => setCategories([]))
  }, [])

  useEffect(() => {
    if (!estCreateur) return
    let ignore = false
    getMyProfile(token)
      .then((result) => {
        if (!ignore) setOwnUserIdPour({ compte, userId: result?.userId ?? null })
      })
      .catch(() => {
        if (!ignore) setOwnUserIdPour({ compte, userId: null })
      })
    return () => {
      ignore = true
    }
  }, [estCreateur, token, compte])

  useEffect(() => {
    let ignore = false
    getCreatorProfile(request.userId)
      .then((result) => {
        if (!ignore) setProfile(result)
      })
      .catch((err) => {
        if (ignore) return
        setError(err?.status === 404
          ? { introuvable: true, message: "Ce créateur n'existe pas ou n'est plus visible." }
          : { introuvable: false, message: err?.status ? err.message : 'Impossible de charger ce profil.' })
      })
      .finally(() => {
        if (!ignore) setLoading(false)
      })
    return () => {
      ignore = true
    }
  }, [request])

  function retry() {
    setLoading(true)
    setError(null)
    setRequest({ userId })
  }

  if (loading) return <main className={styles.container}><p>Chargement…</p></main>

  if (error) {
    return (
      <main className={styles.container}>
        <p role="alert" className={styles.error}>{error.message}</p>
        <div className={styles.actions}>
          {!error.introuvable && <button type="button" onClick={retry}>Réessayer</button>}
          <LienRetour to="/">Retour à la galerie</LienRetour>
        </div>
      </main>
    )
  }

  const lieu = [profile.city, profile.country].filter(Boolean).join(', ')
  // « Signaler » (#46) : réservé aux utilisateurs connectés, masqué sur son propre profil
  const peutSignaler = Boolean(auth.user) && String(ownUserId) !== String(userId)
  const avis = profile.reviews ?? { averageRating: null, count: 0, reviews: [] }

  return (
    <main className={styles.container}>
      <LienRetour to="/">Retour à la galerie</LienRetour>

      <header className={styles.entete}>
        <div className={styles.avatar}>
          {profile.photoUrl ? (
            <img src={profile.photoUrl} alt={`Photo de ${profile.displayName}`} />
          ) : (
            <span aria-hidden="true">{profile.displayName.charAt(0).toUpperCase()}</span>
          )}
        </div>
        <div>
          <h1>{profile.displayName}</h1>
          {lieu && <p className={styles.lieu}>{lieu}</p>}
          {avis.count > 0 && (
            <p className={styles.note}>
              {NOTE.format(avis.averageRating)} / 5 · {avis.count} avis
            </p>
          )}
          <Badges badges={profile.badges} />
        </div>
      </header>

      {profile.offerings?.length > 0 && String(ownUserId) !== String(userId) && (
        <div className={styles.actionsReservation}>
          <Link to={`/createurs/${userId}/reserver`} className={`bouton-lien ${styles.reserver}`}>Réserver</Link>
          <Link to={`/createurs/${userId}/reserver-pack`} className={`bouton-lien ${styles.reserverPack}`}>Réserver un pack</Link>
        </div>
      )}

      <section aria-labelledby="titre-bio">
        <h2 id="titre-bio">À propos</h2>
        <p>{profile.bio || "Ce créateur n'a pas encore rédigé sa présentation."}</p>
      </section>

      <section aria-labelledby="titre-zones">
        <h2 id="titre-zones">Zones d&apos;intervention</h2>
        <p>{profile.serviceAreas || 'Non précisées.'}</p>
      </section>

      <section aria-labelledby="titre-prestations">
        <h2 id="titre-prestations">Prestations</h2>
        {profile.offerings?.length ? (
          <ul className={styles.prestations} aria-label="Prestations proposées">
            {profile.offerings.map((offering) => (
              <li key={offering.id} data-effet="lumiere">
                <h3>{offering.name}</h3>
                <p>
                  {[categories.find((c) => c.id === offering.categoryId)?.name, formatDuree(offering.durationMinutes),
                    formatPrix(offering.basePrice)].filter(Boolean).join(' · ')}
                </p>
                {offering.options.length > 0 && (
                  <ul aria-label={`Options de ${offering.name}`}>
                    {offering.options.map((option) => (
                      <li key={option.id}>{option.name} : + {formatPrix(option.extraPrice)}</li>
                    ))}
                  </ul>
                )}
              </li>
            ))}
          </ul>
        ) : (
          <p>Aucune prestation pour le moment.</p>
        )}
      </section>

      <section aria-labelledby="titre-albums">
        <h2 id="titre-albums">Albums</h2>
        {profile.albums?.length ? (
          profile.albums.map((album) => (
            <div key={album.id} className={styles.album}>
              <h3>{album.name}</h3>
              {album.photos.length ? (
                <ul className={styles.photos} aria-label={`Photos de l'album ${album.name}`}>
                  {album.photos.map((photo, index) => (
                    <li key={photo.id}>
                      {photo.mediaType === 'VIDEO' ? (
                        <video src={photo.url} controls preload="metadata" aria-label={`${album.name}, vidéo ${index + 1}`} />
                      ) : (
                        <img src={photo.url} alt={`${album.name}, photo ${index + 1}`} loading="lazy" data-effet="incline" />
                      )}
                      {peutSignaler && (
                        <BoutonSignaler
                          targetType="MEDIA"
                          targetId={photo.id}
                          libelle={`${album.name}, ${photo.mediaType === 'VIDEO' ? 'vidéo' : 'photo'} ${index + 1}`}
                          token={auth.user?.access_token}
                        />
                      )}
                    </li>
                  ))}
                </ul>
              ) : (
                <p>Cet album ne contient pas encore de photo.</p>
              )}
            </div>
          ))
        ) : (
          <p>Aucun album pour le moment.</p>
        )}
      </section>

      <section aria-labelledby="titre-avis">
        <h2 id="titre-avis">Avis</h2>
        {avis.count > 0 ? (
          <ul className={styles.avis} aria-label="Avis des clients">
            {avis.reviews.map((review) => (
              <li key={review.id} data-effet="lumiere">
                <p className={styles.noteAvis}>
                  {review.rating} / 5 · {DATE_AVIS.format(new Date(review.createdAt))}
                </p>
                <p>{review.comment}</p>
                {peutSignaler && (
                  <BoutonSignaler
                    targetType="REVIEW"
                    targetId={review.id}
                    libelle={`l'avis du ${DATE_AVIS.format(new Date(review.createdAt))}`}
                    token={auth.user?.access_token}
                  />
                )}
              </li>
            ))}
          </ul>
        ) : (
          <p>Aucun avis pour le moment.</p>
        )}
      </section>
    </main>
  )
}
