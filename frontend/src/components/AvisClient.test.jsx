import { cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createReview, deleteReview, getMyReviews, updateReview } from '../api/reviews'
import AvisClient from './AvisClient'

vi.mock('../api/reviews', () => ({
  getMyReviews: vi.fn(),
  createReview: vi.fn(),
  updateReview: vi.fn(),
  deleteReview: vi.fn(),
}))

const RESERVATIONS = [
  { id: 21, creator: { displayName: 'Clara Lecomte' }, offering: { name: 'Reportage mariage' } },
  { id: 22, creator: { displayName: 'Bob Dupont' }, offering: { name: 'Portrait studio' } },
]

const A_EVALUER = { bookingId: 21, creatorId: 3, completedAt: '2027-03-10T10:00:00Z', reviewDeadline: '2027-04-09T10:00:00Z' }
const MON_AVIS = { id: 7, bookingId: 22, creatorId: 4, rating: 4, comment: 'Très pro', createdAt: '2027-03-01T10:00:00Z', updatedAt: null }

function section(titre) {
  return screen.getByRole('heading', { name: titre }).closest('section')
}

describe('AvisClient (#45, wireframe 09)', () => {
  beforeEach(() => {
    vi.mocked(getMyReviews).mockReset().mockResolvedValue({ reviews: [MON_AVIS], reviewable: [A_EVALUER] })
    vi.mocked(createReview).mockReset().mockResolvedValue({})
    vi.mocked(updateReview).mockReset().mockResolvedValue({})
    vi.mocked(deleteReview).mockReset().mockResolvedValue(null)
  })

  afterEach(cleanup)

  it('liste les prestations à évaluer, avec leur date limite, et mes avis', async () => {
    render(<AvisClient reservations={RESERVATIONS} token="jeton" />)

    await screen.findByRole('heading', { name: 'Laisser un avis' })
    const aEvaluer = section('Laisser un avis')
    expect(aEvaluer).toHaveTextContent('Clara Lecomte · Reportage mariage')
    expect(aEvaluer).toHaveTextContent("Avis possible jusqu'au 9 avril 2027")

    const mesAvis = section('Mes avis')
    expect(mesAvis).toHaveTextContent('Bob Dupont · Portrait studio')
    expect(mesAvis).toHaveTextContent('Note : 4 / 5')
    expect(mesAvis).toHaveTextContent('Très pro')
    expect(getMyReviews).toHaveBeenCalledWith('jeton')
  })

  it('publie un avis puis recharge la liste', async () => {
    render(<AvisClient reservations={RESERVATIONS} token="jeton" />)
    await screen.findByRole('heading', { name: 'Laisser un avis' })
    const aEvaluer = section('Laisser un avis')

    fireEvent.change(within(aEvaluer).getByLabelText('Note'), { target: { value: '3' } })
    fireEvent.change(within(aEvaluer).getByLabelText('Votre avis'), { target: { value: 'Bon travail' } })
    fireEvent.click(within(aEvaluer).getByRole('button', { name: "Publier l'avis" }))

    await vi.waitFor(() => expect(getMyReviews).toHaveBeenCalledTimes(2))
    expect(createReview).toHaveBeenCalledWith({ bookingId: 21, rating: 3, comment: 'Bon travail' }, 'jeton')
  })

  it("n'autorise pas l'envoi d'un avis sans texte", async () => {
    render(<AvisClient reservations={RESERVATIONS} token="jeton" />)
    await screen.findByRole('heading', { name: 'Laisser un avis' })

    expect(within(section('Laisser un avis')).getByRole('button', { name: "Publier l'avis" })).toBeDisabled()
  })

  it('modifie un avis existant', async () => {
    render(<AvisClient reservations={RESERVATIONS} token="jeton" />)
    await screen.findByRole('heading', { name: 'Mes avis' })
    const mesAvis = section('Mes avis')

    fireEvent.click(within(mesAvis).getByRole('button', { name: 'Modifier' }))
    expect(within(mesAvis).getByLabelText('Votre avis')).toHaveValue('Très pro')
    fireEvent.change(within(mesAvis).getByLabelText('Note'), { target: { value: '5' } })
    fireEvent.change(within(mesAvis).getByLabelText('Votre avis'), { target: { value: 'Excellent' } })
    fireEvent.click(within(mesAvis).getByRole('button', { name: 'Enregistrer' }))

    await vi.waitFor(() => expect(getMyReviews).toHaveBeenCalledTimes(2))
    expect(updateReview).toHaveBeenCalledWith(7, { rating: 5, comment: 'Excellent' }, 'jeton')
  })

  it('supprime un avis après confirmation', async () => {
    render(<AvisClient reservations={RESERVATIONS} token="jeton" />)
    await screen.findByRole('heading', { name: 'Mes avis' })
    const mesAvis = section('Mes avis')

    fireEvent.click(within(mesAvis).getByRole('button', { name: 'Supprimer' }))
    expect(deleteReview).not.toHaveBeenCalled()
    expect(mesAvis).toHaveTextContent('Supprimer définitivement cet avis ?')
    fireEvent.click(within(mesAvis).getByRole('button', { name: 'Confirmer la suppression' }))

    await vi.waitFor(() => expect(getMyReviews).toHaveBeenCalledTimes(2))
    expect(deleteReview).toHaveBeenCalledWith(7, 'jeton')
  })

  it("n'efface rien si la suppression est annulée (revue de #158)", async () => {
    render(<AvisClient reservations={RESERVATIONS} token="jeton" />)
    await screen.findByRole('heading', { name: 'Mes avis' })
    const mesAvis = section('Mes avis')

    fireEvent.click(within(mesAvis).getByRole('button', { name: 'Supprimer' }))
    fireEvent.click(within(mesAvis).getByRole('button', { name: 'Annuler' }))

    expect(deleteReview).not.toHaveBeenCalled()
    expect(within(mesAvis).queryByRole('button', { name: 'Confirmer la suppression' })).not.toBeInTheDocument()
    expect(within(mesAvis).getByRole('button', { name: 'Supprimer' })).toBeInTheDocument()
  })

  it("affiche l'erreur renvoyée par le serveur", async () => {
    vi.mocked(createReview).mockRejectedValue({ status: 409, message: 'Un avis a déjà été laissé pour la réservation 21.' })
    render(<AvisClient reservations={RESERVATIONS} token="jeton" />)
    await screen.findByRole('heading', { name: 'Laisser un avis' })
    const aEvaluer = section('Laisser un avis')

    fireEvent.change(within(aEvaluer).getByLabelText('Votre avis'), { target: { value: 'Encore' } })
    fireEvent.click(within(aEvaluer).getByRole('button', { name: "Publier l'avis" }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Un avis a déjà été laissé pour la réservation 21.')
  })

  it("garde le formulaire et son texte si l'envoi puis le rechargement échouent (revue de #158)", async () => {
    vi.mocked(createReview).mockRejectedValue({ message: 'Erreur réseau' })
    render(<AvisClient reservations={RESERVATIONS} token="jeton" />)
    await screen.findByRole('heading', { name: 'Laisser un avis' })
    vi.mocked(getMyReviews).mockRejectedValue({ message: 'Impossible de charger vos avis.' })

    fireEvent.change(within(section('Laisser un avis')).getByLabelText('Votre avis'), { target: { value: 'Mon long avis' } })
    fireEvent.click(within(section('Laisser un avis')).getByRole('button', { name: "Publier l'avis" }))

    await vi.waitFor(() => expect(getMyReviews).toHaveBeenCalledTimes(2))
    expect(await screen.findByText('Impossible de charger vos avis.')).toBeInTheDocument()
    expect(screen.getByText('Erreur réseau')).toBeInTheDocument()
    expect(within(section('Laisser un avis')).getByLabelText('Votre avis')).toHaveValue('Mon long avis')
  })

  it('sans avis ni prestation à évaluer', async () => {
    vi.mocked(getMyReviews).mockResolvedValue({ reviews: [], reviewable: [] })
    render(<AvisClient reservations={[]} token="jeton" />)

    expect(await screen.findByText('Aucune prestation terminée à évaluer pour le moment.')).toBeInTheDocument()
    expect(screen.getByText("Vous n'avez encore laissé aucun avis.")).toBeInTheDocument()
  })
})
