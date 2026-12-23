import styles from './Badges.module.css'

/** Libellé et règle (info-bulle) de chaque badge automatique (#51), dans l'ordre renvoyé par l'API. */
const BADGES = {
  NOUVEAU: { libelle: 'Nouveau', regle: 'Moins de 3 prestations terminées' },
  TOP_CREATEUR: { libelle: 'Top créateur', regle: 'Note moyenne d’au moins 4,5 sur au moins 10 avis' },
  REPONSE_RAPIDE: { libelle: 'Réponse rapide', regle: 'Répond en moins de 24 h en moyenne' },
}

/** Badges automatiques d'un créateur (#51) ; rien n'est affiché s'il n'en a aucun. */
export default function Badges({ badges }) {
  const connus = (badges ?? []).filter((badge) => BADGES[badge])
  if (connus.length === 0) return null
  return (
    <ul className={styles.badges} aria-label="Badges">
      {connus.map((badge) => (
        <li key={badge} className={styles[badge]} title={BADGES[badge].regle}>
          {BADGES[badge].libelle}
        </li>
      ))}
    </ul>
  )
}
