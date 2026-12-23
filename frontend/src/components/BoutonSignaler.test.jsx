import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createReport } from '../api/reports'
import BoutonSignaler from './BoutonSignaler'

vi.mock('../api/reports', () => ({ createReport: vi.fn() }))

function renderBouton() {
  return render(<BoutonSignaler targetType="MEDIA" targetId={8} libelle="Mariage, photo 1" token="jeton" />)
}

describe('BoutonSignaler (#46)', () => {
  beforeEach(() => {
    vi.mocked(createReport).mockReset().mockResolvedValue({ id: 1 })
  })

  afterEach(cleanup)

  it('envoie le signalement avec son motif, puis affiche « Signalé »', async () => {
    renderBouton()

    fireEvent.click(screen.getByRole('button', { name: 'Signaler Mariage, photo 1' }))
    fireEvent.change(screen.getByLabelText('Motif (facultatif)'), { target: { value: '  Image choquante  ' } })
    fireEvent.click(screen.getByRole('button', { name: 'Envoyer le signalement' }))

    expect(await screen.findByRole('status')).toHaveTextContent('Signalé, merci.')
    expect(createReport).toHaveBeenCalledWith({ targetType: 'MEDIA', targetId: 8, reason: 'Image choquante' }, 'jeton')
  })

  it('envoie un motif vide comme absent', async () => {
    renderBouton()

    fireEvent.click(screen.getByRole('button', { name: 'Signaler Mariage, photo 1' }))
    fireEvent.click(screen.getByRole('button', { name: 'Envoyer le signalement' }))

    await screen.findByRole('status')
    expect(createReport).toHaveBeenCalledWith({ targetType: 'MEDIA', targetId: 8, reason: null }, 'jeton')
  })

  it('indique un contenu déjà signalé (409)', async () => {
    vi.mocked(createReport).mockRejectedValue({ status: 409, message: 'Vous avez déjà signalé ce contenu.' })
    renderBouton()

    fireEvent.click(screen.getByRole('button', { name: 'Signaler Mariage, photo 1' }))
    fireEvent.click(screen.getByRole('button', { name: 'Envoyer le signalement' }))

    expect(await screen.findByRole('status')).toHaveTextContent('Vous avez déjà signalé ce contenu.')
  })

  it("garde le formulaire ouvert et affiche l'erreur en cas d'échec", async () => {
    vi.mocked(createReport).mockRejectedValue({ status: 500, message: 'Erreur serveur (500).' })
    renderBouton()

    fireEvent.click(screen.getByRole('button', { name: 'Signaler Mariage, photo 1' }))
    fireEvent.click(screen.getByRole('button', { name: 'Envoyer le signalement' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Erreur serveur (500).')
    expect(screen.getByRole('button', { name: 'Envoyer le signalement' })).toBeInTheDocument()
  })

  it('annule sans rien envoyer', () => {
    renderBouton()

    fireEvent.click(screen.getByRole('button', { name: 'Signaler Mariage, photo 1' }))
    fireEvent.click(screen.getByRole('button', { name: 'Annuler' }))

    expect(screen.getByRole('button', { name: 'Signaler Mariage, photo 1' })).toBeInTheDocument()
    expect(createReport).not.toHaveBeenCalled()
  })
})
