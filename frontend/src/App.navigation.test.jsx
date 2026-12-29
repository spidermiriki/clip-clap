import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import App from './App'

let mockAuth

vi.mock('react-oidc-context', () => ({ useAuth: () => mockAuth }))
// App peut appeler GET /api/users/me à la connexion (#97) : aucun appel réseau dans ces tests
vi.mock('./api', () => ({ getJson: vi.fn().mockResolvedValue({}), postJson: vi.fn() }))

const CLAIM_ROLES = 'urn:zitadel:iam:org:project:roles'

function connecteAvecRole(role) {
  return {
    isLoading: false,
    error: null,
    isAuthenticated: true,
    user: { access_token: 'jeton', profile: { sub: `sub-${role}`, email: 'compte@exemple.test', [CLAIM_ROLES]: { [role]: {} } } },
    signinRedirect: vi.fn(),
    signoutRedirect: vi.fn(),
  }
}

function renderApp() {
  return render(
    <MemoryRouter>
      <Routes>
        <Route element={<App />}>
          <Route index element={<p>Galerie</p>} />
        </Route>
      </Routes>
    </MemoryRouter>,
  )
}

describe('App — navigation selon le rôle', () => {
  // Sans `globals: true` dans la config Vitest, Testing Library ne démonte pas le rendu tout seul
  afterEach(cleanup)

  it('un créateur voit « Tableau de bord », « Mon profil » et « Mes albums »', async () => {
    mockAuth = connecteAvecRole('CREATOR')
    renderApp()

    expect(await screen.findByRole('link', { name: 'Tableau de bord' })).toHaveAttribute('href', '/tableau-de-bord')
    expect(screen.getByRole('link', { name: 'Mon profil' })).toHaveAttribute('href', '/mon-profil')
    expect(screen.getByRole('link', { name: 'Mes albums' })).toHaveAttribute('href', '/mes-albums')
  })

  it('un client voit « Mes réservations » mais pas les liens réservés aux créateurs', async () => {
    mockAuth = connecteAvecRole('CLIENT')
    renderApp()

    expect(await screen.findByRole('link', { name: 'Galerie' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Mes réservations' })).toHaveAttribute('href', '/mes-reservations')
    expect(screen.queryByRole('link', { name: 'Tableau de bord' })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Mon profil' })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Mes albums' })).not.toBeInTheDocument()
  })

  it('un visiteur non connecté ne voit que Galerie, Connexion et Inscription', () => {
    mockAuth = { isLoading: false, error: null, isAuthenticated: false, user: null, signinRedirect: vi.fn() }
    renderApp()

    expect(screen.queryByRole('link', { name: 'Mon profil' })).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Inscription' })).toHaveAttribute('href', '/inscription')
  })

  it('signale la page courante dans la navigation', () => {
    mockAuth = { isLoading: false, error: null, isAuthenticated: false, user: null, signinRedirect: vi.fn() }
    renderApp()

    expect(screen.getByRole('link', { name: 'Galerie' })).toHaveAttribute('aria-current', 'page')
    expect(screen.getByRole('link', { name: 'Inscription' })).not.toHaveAttribute('aria-current')
  })

  it('le bouton « Menu » ouvre la navigation, et choisir une page la referme', () => {
    mockAuth = { isLoading: false, error: null, isAuthenticated: false, user: null, signinRedirect: vi.fn() }
    renderApp()

    fireEvent.click(screen.getByRole('button', { name: 'Menu' }))
    expect(screen.getByRole('button', { name: 'Fermer' })).toHaveAttribute('aria-expanded', 'true')

    fireEvent.click(screen.getByRole('link', { name: 'Galerie' }))
    expect(screen.getByRole('button', { name: 'Menu' })).toHaveAttribute('aria-expanded', 'false')
  })
})
