import { Link } from 'react-router-dom'
import styles from './LienRetour.module.css'

/**
 * Lien de retour vers la page précédente du parcours, le même dans toutes les pages.
 *
 * @param {{to: string, children: import('react').ReactNode}} props destination et texte affiché
 */
export default function LienRetour({ to, children }) {
  return (
    <Link to={to} className={styles.retour}>
      <span className={styles.fleche} aria-hidden="true">
        <svg viewBox="0 0 24 24" width="20" height="20">
          <path d="M19 12H5M11 6l-6 6 6 6" />
        </svg>
      </span>
      {children}
    </Link>
  )
}
