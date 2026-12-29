import { useState } from 'react'
import { PALETTES, appliquerPalette, paletteEnregistree } from '../palettes'
import styles from './ChoixPalette.module.css'

/** Trois pastilles, en bas de l'écran, pour changer les couleurs du site. */
export default function ChoixPalette() {
  const [palette, setPalette] = useState(paletteEnregistree)

  function choisir(e) {
    const { left, top, width, height } = e.target.parentElement.getBoundingClientRect()
    setPalette(e.target.value)
    appliquerPalette(e.target.value, { x: left + width / 2, y: top + height / 2 })
  }

  return (
    <fieldset className={styles.choix}>
      <legend>Couleurs du site</legend>
      {PALETTES.map(({ id, nom }) => (
        <label key={id} className={styles.pastille} data-pastille={id} title={nom}>
          <input type="radio" name="palette" value={id} aria-label={nom} checked={palette === id} onChange={choisir} />
        </label>
      ))}
    </fieldset>
  )
}
