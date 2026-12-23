import { cleanup, render, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { getAdminStats } from '../api/admin'
import StatistiquesAdmin from './StatistiquesAdmin'

vi.mock('../api/admin', () => ({ getAdminStats: vi.fn() }))

const STATS = {
  usersByRole: { CLIENT: 12, CREATOR: 5, ADMIN: 1 },
  suspendedUsers: 2,
  bookingsByStatus: { EN_ATTENTE: 3, CONFIRMEE: 4, REFUSEE: 1, ANNULEE: 0, EXPIREE: 2, TERMINEE: 7 },
  creatorsByValidation: { PENDING: 2, VALIDATED: 3, REJECTED: 0 },
}

describe('StatistiquesAdmin (#52)', () => {
  beforeEach(() => {
    vi.mocked(getAdminStats).mockReset().mockResolvedValue(STATS)
  })

  afterEach(cleanup)

  it('affiche les comptes par rôle, les réservations par statut et les créateurs par validation', async () => {
    render(<StatistiquesAdmin token="jeton" />)

    const roles = await screen.findByLabelText('Utilisateurs par rôle')
    expect(within(roles).getByText('Clients').nextElementSibling).toHaveTextContent('12')
    expect(within(roles).getByText('Créateurs').nextElementSibling).toHaveTextContent('5')
    expect(within(roles).getByText('Administrateurs').nextElementSibling).toHaveTextContent('1')
    expect(screen.getByText('dont 2 comptes suspendus')).toBeInTheDocument()

    const reservations = screen.getByLabelText('Réservations par statut')
    expect(within(reservations).getByText('En attente').nextElementSibling).toHaveTextContent('3')
    expect(within(reservations).getByText('Annulée').nextElementSibling).toHaveTextContent('0')
    expect(within(reservations).getByText('Terminée').nextElementSibling).toHaveTextContent('7')

    const createurs = screen.getByLabelText('Créateurs')
    expect(within(createurs).getByText('Validés').nextElementSibling).toHaveTextContent('3')
    expect(within(createurs).getByText('En attente').nextElementSibling).toHaveTextContent('2')
    expect(within(createurs).getByText('Refusés').nextElementSibling).toHaveTextContent('0')

    expect(getAdminStats).toHaveBeenCalledWith('jeton')
  })

  it('accorde « suspendu » au singulier', async () => {
    vi.mocked(getAdminStats).mockResolvedValue({ ...STATS, suspendedUsers: 1 })
    render(<StatistiquesAdmin token="jeton" />)

    expect(await screen.findByText('dont 1 compte suspendu')).toBeInTheDocument()
  })

  it("affiche l'erreur de chargement", async () => {
    vi.mocked(getAdminStats).mockRejectedValue({ status: 500, message: 'Erreur serveur (500).' })
    render(<StatistiquesAdmin token="jeton" />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Erreur serveur (500).')
  })
})
