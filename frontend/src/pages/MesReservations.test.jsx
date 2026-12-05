import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { getClientBookings } from '../api/clientBookings'
import MesReservations from './MesReservations'

vi.mock('react-oidc-context', () => ({ useAuth: () => ({ user: { access_token: 'jeton' } }) }))
vi.mock('../api/clientBookings', () => ({ getClientBookings: vi.fn() }))

const EN_ATTENTE = {
  id: 12,
  status: 'EN_ATTENTE',
  totalPrice: 1350,
  offering: { id: 5, name: 'Reportage mariage' },
  slot: { start: '2027-04-02T14:00:00+02:00', end: '2027-04-02T22:00:00+02:00' },
  creator: { userId: 3, displayName: 'Clara Lecomte' },
  refusalMessage: null,
}

const REFUSEE = {
  id: 13,
  status: 'REFUSEE',
  totalPrice: 300,
  offering: null,
  slot: null,
  creator: { userId: 4, displayName: 'Bob Dupont' },
  refusalMessage: 'Déjà pris ce jour-là',
}

function ligne(texte) {
  return screen.getByText(texte).closest('li')
}

describe('MesReservations (#34, wireframe 09)', () => {
  beforeEach(() => {
    vi.mocked(getClientBookings).mockReset().mockResolvedValue([EN_ATTENTE, REFUSEE])
  })

  afterEach(cleanup)

  it('liste mes réservations avec créateur, créneau, total et statut', async () => {
    render(<MesReservations />)

    const demande = (await screen.findByText('Clara Lecomte')).closest('li')
    expect(demande).toHaveTextContent('Reportage mariage')
    expect(demande).toHaveTextContent('vendredi 2 avril 2027, 14:00 – 22:00')
    expect(demande).toHaveTextContent(/Total : 1\s?350,00\s€/)
    expect(demande).toHaveTextContent('En attente')
  })

  it('affiche prestation et créneau supprimés, et le message de refus', async () => {
    render(<MesReservations />)
    await screen.findByText('Clara Lecomte')

    const refusee = ligne('Bob Dupont')
    expect(refusee).toHaveTextContent('Prestation supprimée')
    expect(refusee).toHaveTextContent('Créneau supprimé')
    expect(refusee).toHaveTextContent('Refusée')
    expect(refusee).toHaveTextContent('Message du créateur : Déjà pris ce jour-là')
  })

  it('filtre par statut', async () => {
    render(<MesReservations />)
    await screen.findByText('Clara Lecomte')

    fireEvent.change(screen.getByLabelText('Filtrer par statut'), { target: { value: 'REFUSEE' } })

    expect(screen.queryByText('Clara Lecomte')).not.toBeInTheDocument()
    expect(screen.getByText('Bob Dupont')).toBeInTheDocument()
  })

  it("indique l'absence de réservation avec ce statut", async () => {
    render(<MesReservations />)
    await screen.findByText('Clara Lecomte')

    fireEvent.change(screen.getByLabelText('Filtrer par statut'), { target: { value: 'TERMINEE' } })

    expect(screen.getByText('Aucune réservation avec ce statut.')).toBeInTheDocument()
  })

  it("indique l'absence de réservation", async () => {
    vi.mocked(getClientBookings).mockResolvedValue([])
    render(<MesReservations />)

    expect(await screen.findByText("Vous n'avez encore fait aucune réservation.")).toBeInTheDocument()
  })

  it('affiche une erreur si le chargement échoue', async () => {
    vi.mocked(getClientBookings).mockRejectedValue({ status: 500, message: 'Impossible de charger vos réservations.' })
    render(<MesReservations />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Impossible de charger vos réservations.')
  })
})
