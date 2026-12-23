import { cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { deleteReportedContent, dismissReports, listReportedContents } from '../api/reports'
import SignalementsAdmin from './SignalementsAdmin'

vi.mock('../api/reports', () => ({ listReportedContents: vi.fn(), deleteReportedContent: vi.fn(), dismissReports: vi.fn() }))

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
    vi.mocked(deleteReportedContent).mockReset().mockResolvedValue(null)
    vi.mocked(dismissReports).mockReset().mockResolvedValue(null)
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

  // ── Traitement (#48) ────────────────────────────────────────────────────

  it('supprime un contenu après confirmation et le retire de la liste (scénario 33)', async () => {
    render(<SignalementsAdmin token="jeton" />)

    fireEvent.click(await screen.findByRole('button', { name: 'Supprimer le contenu n° 8' }))
    expect(deleteReportedContent).not.toHaveBeenCalled()
    expect(screen.getByText('Supprimer définitivement ce contenu ? Il disparaîtra de la plateforme.')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Confirmer la suppression' }))

    expect(await screen.findByRole('status')).toHaveTextContent('Le média n° 8 a été supprimé.')
    expect(deleteReportedContent).toHaveBeenCalledWith('MEDIA', 8, 'jeton')
    expect(screen.queryByRole('img')).not.toBeInTheDocument()
    expect(screen.getByRole('list', { name: 'Contenus signalés' })).toHaveTextContent('Média · 1 signalement')
  })

  it("n'efface rien si la suppression est annulée", async () => {
    render(<SignalementsAdmin token="jeton" />)

    fireEvent.click(await screen.findByRole('button', { name: 'Supprimer le contenu n° 8' }))
    fireEvent.click(screen.getByRole('button', { name: 'Annuler' }))

    expect(deleteReportedContent).not.toHaveBeenCalled()
    expect(screen.getByRole('button', { name: 'Supprimer le contenu n° 8' })).toBeInTheDocument()
  })

  it('lève un signalement : le contenu est conservé et retiré de la liste (scénario 34)', async () => {
    vi.mocked(listReportedContents).mockResolvedValue([{ ...PHOTO, targetType: 'REVIEW', targetId: 5, preview: 'Bof', mediaType: null }])
    render(<SignalementsAdmin token="jeton" />)

    fireEvent.click(await screen.findByRole('button', { name: 'Lever le signalement du contenu n° 5' }))

    expect(await screen.findByRole('status')).toHaveTextContent("Signalement levé : l'avis n° 5 est conservé.")
    expect(dismissReports).toHaveBeenCalledWith('REVIEW', 5, 'jeton')
    expect(screen.queryByRole('list', { name: 'Contenus signalés' })).not.toBeInTheDocument()
    expect(screen.getByText('Aucun contenu signalé.')).toBeInTheDocument()
  })

  it("affiche l'erreur du serveur et garde le contenu dans la liste", async () => {
    vi.mocked(dismissReports).mockRejectedValue({ status: 404, message: 'Aucun signalement ouvert sur le contenu MEDIA 8.' })
    render(<SignalementsAdmin token="jeton" />)

    fireEvent.click(await screen.findByRole('button', { name: 'Lever le signalement du contenu n° 8' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Aucun signalement ouvert sur le contenu MEDIA 8.')
    expect(screen.getByRole('img')).toHaveAttribute('src', PHOTO.preview)
    expect(screen.getByRole('button', { name: 'Lever le signalement du contenu n° 8' })).toBeEnabled()
  })
})
