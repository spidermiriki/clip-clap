import { cleanup, render, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { listReportedContents } from '../api/reports'
import SignalementsAdmin from './SignalementsAdmin'

vi.mock('../api/reports', () => ({ listReportedContents: vi.fn() }))

const PHOTO = {
  targetType: 'MEDIA', targetId: 8, preview: 'https://res.cloudinary.com/demo/photo.jpg', mediaType: 'PHOTO',
  reportCount: 2, reasons: ['Spam'], lastReportedAt: '2027-03-12T10:00:00Z',
}
const SUPPRIME = {
  targetType: 'MEDIA', targetId: 9, preview: null, mediaType: null,
  reportCount: 1, reasons: [], lastReportedAt: '2027-03-01T10:00:00Z',
}

describe('SignalementsAdmin (#46, scénario 32)', () => {
  beforeEach(() => {
    vi.mocked(listReportedContents).mockReset().mockResolvedValue([PHOTO, SUPPRIME])
  })

  afterEach(cleanup)

  it('liste les contenus signalés avec aperçu, nombre de signalements et motifs', async () => {
    render(<SignalementsAdmin token="jeton" />)

    const liste = await screen.findByRole('list', { name: 'Contenus signalés' })
    const [photo, supprime] = within(liste).getAllByRole('listitem').filter((li) => li.parentElement === liste)
    expect(photo).toHaveTextContent('Photo · 2 signalements')
    expect(photo).toHaveTextContent('Dernier signalement le 12 mars 2027')
    expect(within(photo).getByRole('img')).toHaveAttribute('src', PHOTO.preview)
    expect(within(photo).getByRole('list', { name: 'Motifs' })).toHaveTextContent('Spam')
    expect(supprime).toHaveTextContent('Média · 1 signalement')
    expect(supprime).toHaveTextContent('Contenu supprimé depuis le signalement.')
    expect(listReportedContents).toHaveBeenCalledWith('jeton')
  })

  it('sans contenu signalé', async () => {
    vi.mocked(listReportedContents).mockResolvedValue([])
    render(<SignalementsAdmin token="jeton" />)

    expect(await screen.findByText('Aucun contenu signalé.')).toBeInTheDocument()
  })

  it("affiche l'erreur de chargement", async () => {
    vi.mocked(listReportedContents).mockRejectedValue({ status: 500, message: 'Erreur serveur (500).' })
    render(<SignalementsAdmin token="jeton" />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Erreur serveur (500).')
  })
})
