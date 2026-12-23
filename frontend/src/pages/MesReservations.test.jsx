import { cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { cancelBooking, getClientBookings } from '../api/clientBookings'
import MesReservations from './MesReservations'

vi.mock('react-oidc-context', () => ({ useAuth: () => ({ user: { access_token: 'jeton' } }) }))
vi.mock('../api/clientBookings', () => ({ getClientBookings: vi.fn(), cancelBooking: vi.fn() }))
// Avis (#45) : couverts par AvisClient.test.jsx, ici sans avis ni prestation à évaluer
vi.mock('../api/reviews', () => ({ getMyReviews: vi.fn(async () => ({ reviews: [], reviewable: [] })) }))

const EN_ATTENTE = {
  id: 12,
  status: 'EN_ATTENTE',
  totalPrice: 1350,
  offering: { id: 5, name: 'Reportage mariage' },
  slot: { start: '2027-04-02T14:00:00+02:00', end: '2027-04-02T22:00:00+02:00' },
  creator: { userId: 3, displayName: 'Clara Lecomte' },
  refusalMessage: null,
  lateCancellation: false,
}

const REFUSEE = {
  id: 13,
  status: 'REFUSEE',
  totalPrice: 300,
  offering: null,
  slot: null,
  creator: { userId: 4, displayName: 'Bob Dupont' },
  refusalMessage: 'Déjà pris ce jour-là',
  lateCancellation: false,
}

const ANNULEE_TARDIVE = {
  id: 14,
  status: 'ANNULEE',
  totalPrice: 450,
  offering: { id: 6, name: 'Portrait studio' },
  slot: { start: '2027-05-01T09:00:00+02:00', end: '2027-05-01T10:00:00+02:00' },
  creator: { userId: 5, displayName: 'Alice Martin' },
  refusalMessage: null,
  lateCancellation: true,
}

function ligne(texte) {
  return screen.getByText(texte).closest('li')
}

describe('MesReservations (#34, wireframe 09)', () => {
  beforeEach(() => {
    vi.mocked(getClientBookings).mockReset().mockResolvedValue([EN_ATTENTE, REFUSEE])
    vi.mocked(cancelBooking).mockReset()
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

  it('affiche « Annulation tardive » sur une réservation annulée à moins de 48 h', async () => {
    vi.mocked(getClientBookings).mockResolvedValue([ANNULEE_TARDIVE])
    render(<MesReservations />)
    await screen.findByText('Alice Martin')

    expect(ligne('Alice Martin')).toHaveTextContent('Annulation tardive (moins de 48 h avant le créneau)')
  })

  it('ne propose « Annuler » que sur les demandes en attente ou confirmées', async () => {
    render(<MesReservations />)
    await screen.findByText('Clara Lecomte')

    expect(within(ligne('Clara Lecomte')).getByRole('button', { name: 'Annuler' })).toBeInTheDocument()
    expect(within(ligne('Bob Dupont')).queryByRole('button', { name: 'Annuler' })).not.toBeInTheDocument()
  })

  it('annule une réservation puis recharge la liste', async () => {
    vi.mocked(cancelBooking).mockResolvedValue({ ...EN_ATTENTE, status: 'ANNULEE', lateCancellation: false })
    render(<MesReservations />)
    await screen.findByText('Clara Lecomte')

    fireEvent.click(screen.getByRole('button', { name: 'Annuler' }))

    expect(cancelBooking).toHaveBeenCalledWith(12, 'jeton')
    await vi.waitFor(() => expect(getClientBookings).toHaveBeenCalledTimes(2))
  })

  it('affiche l’erreur du backend (409 créneau déjà commencé)', async () => {
    vi.mocked(cancelBooking).mockRejectedValue({ status: 409, message: 'Créneau déjà commencé : 12' })
    render(<MesReservations />)
    await screen.findByText('Clara Lecomte')

    fireEvent.click(screen.getByRole('button', { name: 'Annuler' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Créneau déjà commencé : 12')
  })
})
