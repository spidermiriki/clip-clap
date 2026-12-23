import { useEffect, useState } from 'react'
import { getStats } from '../api/catalog'
import styles from './StatsAccueil.module.css'

const NOMBRE = new Intl.NumberFormat('fr-BE', { maximumFractionDigits: 1 })

function pluriel(n, singulier, plurielTexte) {
  return n > 1 ? plurielTexte : singulier
}

/** « 45 min », « 5 h », « 2 j » : unité adaptée au délai moyen de réponse. */
function formatDelai(heures) {
  if (heures < 1) return `${Math.max(1, Math.round(heures * 60))} min`
  if (heures < 48) return `${NOMBRE.format(heures)} h`
  return `${NOMBRE.format(heures / 24)} j`
}

/**
 * Chiffres clés de l'accueil (#76), sous l'accroche de la galerie (wireframe 01). Un chiffre sans
 * donnée n'est pas affiché ; en cas d'erreur, le bandeau disparaît sans gêner la galerie.
 */
export default function StatsAccueil() {
  const [stats, setStats] = useState(null)

  useEffect(() => {
    let ignore = false
    getStats()
      .then((result) => {
        if (!ignore) setStats(result)
      })
      .catch(() => {
        if (!ignore) setStats(null)
      })
    return () => {
      ignore = true
    }
  }, [])

  if (!stats) return null

  const chiffres = [
    { valeur: NOMBRE.format(stats.activeCreators), libelle: pluriel(stats.activeCreators, 'créateur actif', 'créateurs actifs') },
    stats.completedBookings != null && {
      valeur: NOMBRE.format(stats.completedBookings),
      libelle: pluriel(stats.completedBookings, 'prestation terminée', 'prestations terminées'),
    },
    stats.averageRating != null && { valeur: `${NOMBRE.format(stats.averageRating)} / 5`, libelle: 'note moyenne' },
    stats.averageResponseHours != null && {
      valeur: formatDelai(stats.averageResponseHours),
      libelle: 'délai moyen de réponse',
    },
  ].filter(Boolean)

  return (
    <ul className={styles.stats} aria-label="Chiffres clés">
      {chiffres.map((chiffre) => (
        <li key={chiffre.libelle}>
          <strong>{chiffre.valeur}</strong> {chiffre.libelle}
        </li>
      ))}
    </ul>
  )
}
