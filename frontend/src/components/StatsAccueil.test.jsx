import { cleanup, render, screen } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { getStats } from '../api/catalog'
import StatsAccueil from './StatsAccueil'

vi.mock('../api/catalog', () => ({ getStats: vi.fn() }))

describe('StatsAccueil (#76)', () => {
  beforeEach(() => {
    vi.mocked(getStats).mockReset()
  })

  afterEach(cleanup)

  it('affiche les quatre chiffres clés', async () => {
    vi.mocked(getStats).mockResolvedValue({
      activeCreators: 12, completedBookings: 34, averageRating: 4.56, averageResponseHours: 5.24,
    })
    render(<StatsAccueil />)

    const stats = await screen.findByRole('list', { name: 'Chiffres clés' })
    expect(stats).toHaveTextContent('12 créateurs actifs')
    expect(stats).toHaveTextContent('34 prestations terminées')
    expect(stats).toHaveTextContent('4,6 / 5 note moyenne')
    expect(stats).toHaveTextContent('5,2 h délai moyen de réponse')
  })

  it('masque les chiffres sans donnée et accorde au singulier', async () => {
    vi.mocked(getStats).mockResolvedValue({
      activeCreators: 1, completedBookings: null, averageRating: null, averageResponseHours: null,
    })
    render(<StatsAccueil />)

    const stats = await screen.findByRole('list', { name: 'Chiffres clés' })
    expect(stats).toHaveTextContent('1 créateur actif')
    expect(screen.getAllByRole('listitem')).toHaveLength(1)
  })

  it('adapte l\'unité du délai de réponse', async () => {
    vi.mocked(getStats).mockResolvedValue({
      activeCreators: 3, completedBookings: 1, averageRating: 5, averageResponseHours: 0.5,
    })
    render(<StatsAccueil />)

    const stats = await screen.findByRole('list', { name: 'Chiffres clés' })
    expect(stats).toHaveTextContent('1 prestation terminée')
    expect(stats).toHaveTextContent('30 min délai moyen de réponse')
  })

  it('affiche les longs délais en jours', async () => {
    vi.mocked(getStats).mockResolvedValue({
      activeCreators: 3, completedBookings: null, averageRating: null, averageResponseHours: 60,
    })
    render(<StatsAccueil />)

    expect(await screen.findByRole('list', { name: 'Chiffres clés' })).toHaveTextContent('2,5 j délai moyen de réponse')
  })

  it("ne montre rien en cas d'erreur", async () => {
    vi.mocked(getStats).mockRejectedValue({ status: 500, message: 'Erreur serveur (500).' })
    const { container } = render(<StatsAccueil />)

    await vi.waitFor(() => expect(getStats).toHaveBeenCalled())
    expect(container).toBeEmptyDOMElement()
  })
})
