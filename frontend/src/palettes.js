// Palettes du site (couleurs dans index.css, sous [data-palette]). Le choix du visiteur reste
// dans son navigateur : rien n'est envoyé au backend.
export const PALETTES = [
  { id: 'charbon', nom: 'Charbon, bleu royal et mandarine' },
  { id: 'guimauve', nom: 'Guimauve, violet et rose' },
  { id: 'jade', nom: 'Jade, bleu abysse et rose bébé' },
]

const CLE = 'clic-clap-palette'

/** Dernière palette choisie, ou la première si aucune n'est enregistrée ou lisible. */
export function paletteEnregistree() {
  try {
    const id = localStorage.getItem(CLE)
    return PALETTES.some((p) => p.id === id) ? id : PALETTES[0].id
  } catch {
    return PALETTES[0].id
  }
}

/**
 * Applique une palette à tout le site.
 *
 * @param {string} id identifiant de la palette
 * @param {{x: number, y: number}} [origine] point de l'écran d'où la nouvelle couleur se déploie
 */
export function appliquerPalette(id, origine) {
  const racine = document.documentElement
  const changer = () => {
    racine.dataset.palette = id
  }
  try {
    localStorage.setItem(CLE, id)
  } catch {
    // Stockage refusé : la palette vaut pour cette visite seulement
  }
  if (!origine || !document.startViewTransition || matchMedia('(prefers-reduced-motion: reduce)').matches) {
    changer()
    return
  }
  racine.style.setProperty('--origine', `${origine.x}px ${origine.y}px`)
  document.startViewTransition(changer)
}
