import { act, cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { useAuth } from 'react-oidc-context'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { getCreatorProfile } from '../api/catalog'
import { getMyProfile } from '../api/creators'
import ProfilPublic from './ProfilPublic'

vi.mock('../api/catalog', () => ({ getCreatorProfile: vi.fn(), getCategories: vi.fn(async () => [{ id: 1, name: 'Mariage' }]) }))
vi.mock('../api/creators', () => ({ getMyProfile: vi.fn() }))
vi.mock('react-oidc-context', () => ({ useAuth: vi.fn() }))

const PROFIL = {
  userId: 3,
  displayName: 'Clara Lecomte',
  photoUrl: null,
  bio: 'Photographe de mariage depuis dix ans.',
  city: 'Mons',
  country: 'Belgique',
  serviceAreas: 'Hainaut, Bruxelles',
  offerings: [{ id: 1, name: 'Shooting portrait', durationMinutes: 60, basePrice: 100, options: [] }],
}

function renderProfil(url) {
  return render(
    <MemoryRouter initialEntries={[url]}>
      <Routes>
        <Route path="/" element={<p>Galerie</p>} />
        <Route path="/createurs/:userId" element={<ProfilPublic />} />
      </Routes>
    </MemoryRouter>,
  )
}

describe('ProfilPublic (#17)', () => {
  beforeEach(() => {
    vi.mocked(getCreatorProfile).mockReset()
    vi.mocked(getMyProfile).mockReset()
    // Visiteur anonyme par défaut : pas de rôle, getMyProfile jamais appelée
    vi.mocked(useAuth).mockReset().mockReturnValue({ user: null })
  })

  // Sans `globals: true` dans la config Vitest, Testing Library ne démonte pas le rendu tout seul
  afterEach(cleanup)

  it('affiche nom, ville, pays, bio et zones d\'intervention', async () => {
    vi.mocked(getCreatorProfile).mockResolvedValue(PROFIL)
    renderProfil('/createurs/3')

    expect(await screen.findByRole('heading', { level: 1, name: 'Clara Lecomte' })).toBeInTheDocument()
    expect(getCreatorProfile).toHaveBeenCalledWith('3')
    expect(screen.getByText('Mons, Belgique')).toBeInTheDocument()
    expect(screen.getByText('Photographe de mariage depuis dix ans.')).toBeInTheDocument()
    expect(screen.getByText('Hainaut, Bruxelles')).toBeInTheDocument()
  })

  it('affiche les badges du créateur sous son nom (#51)', async () => {
    vi.mocked(getCreatorProfile).mockResolvedValue({ ...PROFIL, badges: ['NOUVEAU', 'REPONSE_RAPIDE'] })
    renderProfil('/createurs/3')

    const badges = await screen.findByRole('list', { name: 'Badges' })
    expect(badges).toHaveTextContent('Nouveau')
    expect(badges).toHaveTextContent('Réponse rapide')
  })

  it('propose un lien « Réserver » vers la page de réservation (#29)', async () => {
    vi.mocked(getCreatorProfile).mockResolvedValue(PROFIL)
    renderProfil('/createurs/3')

    expect(await screen.findByRole('link', { name: 'Réserver' })).toHaveAttribute('href', '/createurs/3/reserver')
  })

  it('propose un lien « Réserver un pack » vers la réservation multiple (#41)', async () => {
    vi.mocked(getCreatorProfile).mockResolvedValue(PROFIL)
    renderProfil('/createurs/3')

    expect(await screen.findByRole('link', { name: 'Réserver un pack' }))
      .toHaveAttribute('href', '/createurs/3/reserver-pack')
  })

  it('masque « Réserver » sans aucune prestation', async () => {
    vi.mocked(getCreatorProfile).mockResolvedValue({ ...PROFIL, offerings: [] })
    renderProfil('/createurs/3')

    await screen.findByText('Aucune prestation pour le moment.')
    expect(screen.queryByRole('link', { name: 'Réserver' })).not.toBeInTheDocument()
  })

  it('masque « Réserver » sur son propre profil créateur (scénario 22)', async () => {
    vi.mocked(getCreatorProfile).mockResolvedValue(PROFIL)
    vi.mocked(useAuth).mockReturnValue({
      user: { access_token: 'jeton', profile: { 'urn:zitadel:iam:org:project:roles': { CREATOR: {} } } },
    })
    vi.mocked(getMyProfile).mockResolvedValue({ userId: 3 })
    renderProfil('/createurs/3')

    await screen.findByRole('heading', { level: 1, name: 'Clara Lecomte' })
    expect(await screen.findByText('Shooting portrait')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Réserver' })).not.toBeInTheDocument()
  })

  it('garde « Réserver » pour un créateur qui visite le profil d\'un autre créateur', async () => {
    vi.mocked(getCreatorProfile).mockResolvedValue(PROFIL)
    vi.mocked(useAuth).mockReturnValue({
      user: { access_token: 'jeton', profile: { 'urn:zitadel:iam:org:project:roles': { CREATOR: {} } } },
    })
    vi.mocked(getMyProfile).mockResolvedValue({ userId: 42 })
    renderProfil('/createurs/3')

    expect(await screen.findByRole('link', { name: 'Réserver' })).toBeInTheDocument()
  })

  it('affiche les albums et leurs photos (#15)', async () => {
    vi.mocked(getCreatorProfile).mockResolvedValue({
      ...PROFIL,
      albums: [{ id: 1, name: 'Mariages', photos: [{ id: 10, url: 'https://exemple.test/1.jpg' }, { id: 11, url: 'https://exemple.test/2.jpg' }] }],
    })
    renderProfil('/createurs/3')

    expect(await screen.findByRole('heading', { level: 3, name: 'Mariages' })).toBeInTheDocument()
    expect(screen.getByAltText('Mariages, photo 2')).toHaveAttribute('src', 'https://exemple.test/2.jpg')
  })

  it('affiche les prestations avec durée, prix et options (#27, scénarios 10 et 11)', async () => {
    vi.mocked(getCreatorProfile).mockResolvedValue({
      ...PROFIL,
      offerings: [{
        id: 5,
        name: 'Reportage mariage',
        durationMinutes: 480,
        basePrice: 1200,
        options: [{ id: 9, name: 'Drone', extraPrice: 150 }],
      }],
    })
    renderProfil('/createurs/3')

    expect(await screen.findByRole('heading', { level: 3, name: 'Reportage mariage' })).toBeInTheDocument()
    expect(screen.getByText(/^8 h · 1\s?200,00\s€$/)).toBeInTheDocument()
    expect(screen.getByRole('list', { name: 'Options de Reportage mariage' })).toHaveTextContent(/Drone : \+ 150,00\s€/)
  })

  it("affiche la catégorie d'une prestation (#123)", async () => {
    vi.mocked(getCreatorProfile).mockResolvedValue({
      ...PROFIL,
      offerings: [{ id: 5, name: 'Reportage mariage', durationMinutes: 480, basePrice: 1200, categoryId: 1, options: [] }],
    })
    renderProfil('/createurs/3')

    expect(await screen.findByText(/^Mariage · 8 h · 1\s?200,00\s€$/)).toBeInTheDocument()
  })

  it('affiche la note moyenne et les avis des clients (#45, scénario 28)', async () => {
    vi.mocked(getCreatorProfile).mockResolvedValue({
      ...PROFIL,
      reviews: {
        averageRating: 4.5,
        count: 2,
        reviews: [
          { id: 2, rating: 5, comment: 'Photos magnifiques', createdAt: '2027-03-12T10:00:00Z', updatedAt: null },
          { id: 1, rating: 4, comment: 'Très pro', createdAt: '2027-03-01T10:00:00Z', updatedAt: null },
        ],
      },
    })
    renderProfil('/createurs/3')

    expect(await screen.findByText('4,5 / 5 · 2 avis')).toBeInTheDocument()
    const avis = screen.getByRole('list', { name: 'Avis des clients' })
    expect(avis).toHaveTextContent('5 / 5 · 12 mars 2027')
    expect(avis).toHaveTextContent('Photos magnifiques')
    expect(avis).toHaveTextContent('Très pro')
  })

  it('indique l\'absence d\'avis', async () => {
    vi.mocked(getCreatorProfile).mockResolvedValue({ ...PROFIL, reviews: { averageRating: null, count: 0, reviews: [] } })
    renderProfil('/createurs/3')

    expect(await screen.findByText('Aucun avis pour le moment.')).toBeInTheDocument()
    expect(screen.queryByText(/ avis$/)).not.toBeInTheDocument()
  })

  it('indique l\'absence de prestation', async () => {
    vi.mocked(getCreatorProfile).mockResolvedValue({ ...PROFIL, offerings: [] })
    renderProfil('/createurs/3')

    expect(await screen.findByText('Aucune prestation pour le moment.')).toBeInTheDocument()
  })

  it('annonce un créateur introuvable (404) sans proposer de réessayer', async () => {
    vi.mocked(getCreatorProfile).mockRejectedValue({ status: 404, message: 'Aucun créateur public' })
    renderProfil('/createurs/999')

    expect(await screen.findByRole('alert')).toHaveTextContent("Ce créateur n'existe pas ou n'est plus visible.")
    expect(screen.queryByRole('button', { name: 'Réessayer' })).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Retour à la galerie' })).toHaveAttribute('href', '/')
  })

  it('propose de réessayer après une panne réseau', async () => {
    vi.mocked(getCreatorProfile)
      .mockRejectedValueOnce(new TypeError('Failed to fetch'))
      .mockResolvedValueOnce(PROFIL)
    renderProfil('/createurs/3')

    expect(await screen.findByRole('alert')).toHaveTextContent('Impossible de charger ce profil.')
    fireEvent.click(screen.getByRole('button', { name: 'Réessayer' }))

    expect(await screen.findByRole('heading', { level: 1, name: 'Clara Lecomte' })).toBeInTheDocument()
  })

  const AVEC_PHOTO = {
    ...PROFIL,
    albums: [{ id: 1, name: 'Mariages', photos: [{ id: 10, url: 'https://exemple.test/p.jpg', mediaType: 'PHOTO' }] }],
  }

  it('propose « Signaler » sur chaque média à un utilisateur connecté (#46)', async () => {
    vi.mocked(getCreatorProfile).mockResolvedValue(AVEC_PHOTO)
    vi.mocked(useAuth).mockReturnValue({ user: { access_token: 'jeton', profile: {} } })
    renderProfil('/createurs/3')

    expect(await screen.findByRole('button', { name: 'Signaler Mariages, photo 1' })).toBeInTheDocument()
  })

  it('masque « Signaler » pour un visiteur non connecté (#46)', async () => {
    vi.mocked(getCreatorProfile).mockResolvedValue(AVEC_PHOTO)
    renderProfil('/createurs/3')

    await screen.findByAltText('Mariages, photo 1')
    expect(screen.queryByRole('button', { name: /^Signaler/ })).not.toBeInTheDocument()
  })

  it('masque « Signaler » sur son propre profil créateur (#46)', async () => {
    vi.mocked(getCreatorProfile).mockResolvedValue(AVEC_PHOTO)
    vi.mocked(useAuth).mockReturnValue({
      user: { access_token: 'jeton', profile: { 'urn:zitadel:iam:org:project:roles': { CREATOR: {} } } },
    })
    vi.mocked(getMyProfile).mockResolvedValue({ userId: 3 })
    renderProfil('/createurs/3')

    await screen.findByAltText('Mariages, photo 1')
    await vi.waitFor(() => expect(getMyProfile).toHaveBeenCalled())
    await vi.waitFor(() => expect(screen.queryByRole('button', { name: /^Signaler/ })).not.toBeInTheDocument())
  })

  const AVEC_AVIS = {
    ...PROFIL,
    reviews: {
      averageRating: 2,
      count: 1,
      reviews: [{ id: 7, rating: 2, comment: 'Décevant', createdAt: '2027-03-12T10:00:00Z', updatedAt: null }],
    },
  }

  it('propose « Signaler » sur chaque avis à un utilisateur connecté (#46, scénario 32)', async () => {
    vi.mocked(getCreatorProfile).mockResolvedValue(AVEC_AVIS)
    vi.mocked(useAuth).mockReturnValue({ user: { access_token: 'jeton', profile: {} } })
    renderProfil('/createurs/3')

    const avis = await screen.findByRole('list', { name: 'Avis des clients' })
    expect(within(avis).getByRole('button', { name: "Signaler l'avis du 12 mars 2027" })).toBeInTheDocument()
  })

  it('masque « Signaler » sur les avis pour un visiteur non connecté (#46)', async () => {
    vi.mocked(getCreatorProfile).mockResolvedValue(AVEC_AVIS)
    renderProfil('/createurs/3')

    const avis = await screen.findByRole('list', { name: 'Avis des clients' })
    expect(within(avis).queryByRole('button', { name: /^Signaler/ })).not.toBeInTheDocument()
  })

  it('affiche une vidéo avec un lecteur (#94)', async () => {
    vi.mocked(getCreatorProfile).mockResolvedValue({
      ...PROFIL,
      albums: [{ id: 2, name: 'Clips musicaux', photos: [{ id: 20, url: 'https://exemple.test/clip.mp4', mediaType: 'VIDEO' }] }],
    })
    renderProfil('/createurs/3')

    const lecteur = await screen.findByLabelText('Clips musicaux, vidéo 1')
    expect(lecteur.tagName).toBe('VIDEO')
    expect(lecteur).toHaveAttribute('controls')
  })

  it("garde « Réserver » masqué sur son propre profil quand le jeton est renouvelé (revue de #168)", async () => {
    const roles = { 'urn:zitadel:iam:org:project:roles': { CREATOR: {} } }
    vi.mocked(getCreatorProfile).mockResolvedValue(PROFIL)
    vi.mocked(useAuth).mockReturnValue({ user: { access_token: 'jeton', profile: { sub: 'sub-clara', ...roles } } })
    let repondre
    vi.mocked(getMyProfile)
      .mockResolvedValueOnce({ userId: 3 })
      .mockReturnValueOnce(new Promise((resolve) => { repondre = resolve }))
    const { rerender } = renderProfil('/createurs/3')
    await screen.findByRole('heading', { name: 'Clara Lecomte' })
    await vi.waitFor(() => expect(getMyProfile).toHaveBeenCalledTimes(1))
    await vi.waitFor(() => expect(screen.queryByRole('link', { name: 'Réserver' })).not.toBeInTheDocument())

    // Même compte, nouveau jeton : le rechargement de getMyProfile est encore en cours
    vi.mocked(useAuth).mockReturnValue({ user: { access_token: 'jeton-renouvele', profile: { sub: 'sub-clara', ...roles } } })
    rerender(
      <MemoryRouter initialEntries={['/createurs/3']}>
        <Routes>
          <Route path="/createurs/:userId" element={<ProfilPublic />} />
        </Routes>
      </MemoryRouter>,
    )
    await vi.waitFor(() => expect(getMyProfile).toHaveBeenCalledWith('jeton-renouvele'))

    expect(screen.queryByRole('link', { name: 'Réserver' })).not.toBeInTheDocument()
    await act(async () => repondre({ userId: 3 }))
    expect(screen.queryByRole('link', { name: 'Réserver' })).not.toBeInTheDocument()
  })

  it("réaffiche « Réserver » sur ce profil après la déconnexion du créateur (#138)", async () => {
    vi.mocked(getCreatorProfile).mockResolvedValue(PROFIL)
    vi.mocked(useAuth).mockReturnValue({
      user: { access_token: 'jeton', profile: { 'urn:zitadel:iam:org:project:roles': { CREATOR: {} } } },
    })
    vi.mocked(getMyProfile).mockResolvedValue({ userId: 3 })
    const { rerender } = renderProfil('/createurs/3')
    await screen.findByRole('heading', { name: 'Clara Lecomte' })
    await vi.waitFor(() => expect(screen.queryByRole('link', { name: 'Réserver' })).not.toBeInTheDocument())

    vi.mocked(useAuth).mockReturnValue({ user: null })
    rerender(
      <MemoryRouter initialEntries={['/createurs/3']}>
        <Routes>
          <Route path="/createurs/:userId" element={<ProfilPublic />} />
        </Routes>
      </MemoryRouter>,
    )

    expect(await screen.findByRole('link', { name: 'Réserver' })).toBeInTheDocument()
  })
})
