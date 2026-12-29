import styles from './Diaphragme.module.css'

const LAMES = [0, 1, 2, 3, 4, 5, 6, 7]

/** Diaphragme d'objectif, purement décoratif : il s'ouvre et se ferme selon la souris. */
export default function Diaphragme() {
  return (
    <svg className={styles.diaphragme} viewBox="-110 -110 220 220" aria-hidden="true">
      <clipPath id="objectif"><circle r="96" /></clipPath>
      <circle r="96" className={styles.fond} />
      <g clipPath="url(#objectif)">
        <g className={styles.lames}>
          {LAMES.map((i) => (
            <g key={i} transform={`rotate(${i * 45})`}>
              {/* Pointe de la lame au bord de l'ouverture, côtés à 67,5° et 112,5° */}
              <path className={styles.lame} d="M0 0L-115 277L115 277Z" />
            </g>
          ))}
        </g>
      </g>
      <circle r="101" className={styles.bague} />
    </svg>
  )
}
