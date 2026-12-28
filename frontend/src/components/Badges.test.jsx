import { cleanup, render, screen, within } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import Badges from './Badges'

describe('Badges (#51)', () => {
  afterEach(cleanup)

  it('affiche chaque badge avec sa règle en info-bulle', () => {
    render(<Badges badges={['TOP_CREATEUR', 'REPONSE_RAPIDE']} />)

    const items = within(screen.getByRole('list', { name: 'Badges' })).getAllByRole('listitem')
    expect(items.map((li) => li.textContent)).toEqual(['Top créateur', 'Réponse rapide'])
    expect(items[0]).toHaveAttribute('title', 'Note moyenne d’au moins 4,5 sur au moins 10 avis')
    expect(items[1]).toHaveAttribute('title', 'Répond en moins de 24 h en moyenne')
  })

  it("n'affiche rien sans badge", () => {
    const { container } = render(<Badges badges={[]} />)

    expect(container).toBeEmptyDOMElement()
  })

  it('ignore un badge inconnu et une liste absente', () => {
    const { container, rerender } = render(<Badges badges={['INCONNU']} />)
    expect(container).toBeEmptyDOMElement()

    rerender(<Badges />)
    expect(container).toBeEmptyDOMElement()
  })
})
