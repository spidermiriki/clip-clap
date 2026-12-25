import { cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { listUsers, reactivateUser, suspendUser } from '../api/admin'
import ComptesAdmin from './ComptesAdmin'

vi.mock('../api/admin', () => ({ listUsers: vi.fn(), suspendUser: vi.fn(), reactivateUser: vi.fn() }))

const CLARA = { id: 3, email: 'clara@exemple.test', role: 'CREATOR', suspended: false, createdAt: '2026-11-02T10:00:00Z' }
const LEA = { id: 4, email: 'lea@exemple.test', role: 'CLIENT', suspended: true, createdAt: '2026-11-05T10:00:00Z' }
const ADMIN = { id: 1, email: 'admin@exemple.test', role: 'ADMIN', suspended: false, createdAt: '2026-10-01T10:00:00Z' }

const ligne = (email) => screen.getByText(email).closest('li')

describe('ComptesAdmin (#174, scénario 39)', () => {
  beforeEach(() => {
    vi.mocked(listUsers).mockReset().mockResolvedValue([CLARA, LEA, ADMIN])
    vi.mocked(suspendUser).mockReset().mockResolvedValue(undefined)
    vi.mocked(reactivateUser).mockReset().mockResolvedValue(undefined)
  })

  afterEach(cleanup)

  it('liste les comptes avec rôle, date d’inscription et statut', async () => {
    render(<ComptesAdmin token="jeton" />)

    await screen.findByRole('list', { name: 'Comptes' })
    expect(ligne(CLARA.email)).toHaveTextContent('Créateur · inscrit le 2 novembre 2026')
    expect(ligne(LEA.email)).toHaveTextContent('Suspendu')
    expect(within(ligne(LEA.email)).getByRole('button', { name: `Réactiver ${LEA.email}` })).toBeInTheDocument()
    expect(within(ligne(ADMIN.email)).queryByRole('button')).not.toBeInTheDocument()
    expect(listUsers).toHaveBeenCalledWith('jeton')
  })

  it('suspend un compte après confirmation', async () => {
    render(<ComptesAdmin token="jeton" />)

    fireEvent.click(await screen.findByRole('button', { name: `Suspendre ${CLARA.email}` }))
    expect(screen.getByText(/son profil disparaîtra de la galerie/)).toBeInTheDocument()
    expect(suspendUser).not.toHaveBeenCalled()
    fireEvent.click(screen.getByRole('button', { name: 'Confirmer la suspension' }))

    expect(await within(ligne(CLARA.email)).findByText('Suspendu')).toBeInTheDocument()
    expect(suspendUser).toHaveBeenCalledWith(3, 'jeton')
    expect(within(ligne(CLARA.email)).getByRole('button', { name: `Réactiver ${CLARA.email}` })).toBeInTheDocument()
  })

  it('annule la suspension sans appeler l’API', async () => {
    render(<ComptesAdmin token="jeton" />)

    fireEvent.click(await screen.findByRole('button', { name: `Suspendre ${CLARA.email}` }))
    fireEvent.click(screen.getByRole('button', { name: 'Annuler' }))

    expect(suspendUser).not.toHaveBeenCalled()
    expect(screen.getByRole('button', { name: `Suspendre ${CLARA.email}` })).toBeInTheDocument()
  })

  it('réactive un compte suspendu', async () => {
    render(<ComptesAdmin token="jeton" />)

    fireEvent.click(await screen.findByRole('button', { name: `Réactiver ${LEA.email}` }))

    expect(await within(ligne(LEA.email)).findByRole('button', { name: `Suspendre ${LEA.email}` })).toBeInTheDocument()
    expect(reactivateUser).toHaveBeenCalledWith(4, 'jeton')
    expect(ligne(LEA.email)).not.toHaveTextContent('Suspendu')
  })

  it('affiche le refus du backend et garde le compte actif', async () => {
    vi.mocked(suspendUser).mockRejectedValue({ status: 409, message: 'Un compte administrateur ne peut pas être suspendu' })
    render(<ComptesAdmin token="jeton" />)

    fireEvent.click(await screen.findByRole('button', { name: `Suspendre ${CLARA.email}` }))
    fireEvent.click(screen.getByRole('button', { name: 'Confirmer la suspension' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Un compte administrateur ne peut pas être suspendu')
    expect(ligne(CLARA.email)).not.toHaveTextContent('Suspendu')
  })

  it("affiche l'erreur de chargement", async () => {
    vi.mocked(listUsers).mockRejectedValue({ status: 500, message: 'Erreur serveur (500).' })
    render(<ComptesAdmin token="jeton" />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Erreur serveur (500).')
  })
})
