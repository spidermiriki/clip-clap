import { useEffect } from 'react'

/**
 * Suit la souris sur les blocs qui portent `data-effet` et leur donne sa position, de 0 à 1,
 * dans les variables CSS --sx et --sy. Le dessin des effets est dans effets.css.
 *
 * Un seul écouteur pour tout le site, une mise à jour par image au plus. Rien au doigt, ni si
 * la personne a demandé moins d'animations.
 */
export function useEffetsSouris() {
  useEffect(() => {
    let image = 0

    function suivre(e) {
      if (e.pointerType !== 'mouse') return
      const bloc = e.target.closest?.('[data-effet]')
      if (!bloc) return
      const { clientX, clientY } = e
      cancelAnimationFrame(image)
      image = requestAnimationFrame(() => {
        if (window.matchMedia?.('(prefers-reduced-motion: reduce)').matches) return
        const cadre = bloc.getBoundingClientRect()
        if (!cadre.width || !cadre.height) return
        bloc.style.setProperty('--sx', ((clientX - cadre.left) / cadre.width).toFixed(3))
        bloc.style.setProperty('--sy', ((clientY - cadre.top) / cadre.height).toFixed(3))
      })
    }

    document.addEventListener('pointermove', suivre, { passive: true })
    return () => {
      document.removeEventListener('pointermove', suivre)
      cancelAnimationFrame(image)
    }
  }, [])
}
