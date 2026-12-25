import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createCategory, deleteCategory, listAdminCategories, renameCategory } from '../api/admin'
import CategoriesAdmin from './CategoriesAdmin'

vi.mock('../api/admin', () => ({
  listAdminCategories: vi.fn(),
  createCategory: vi.fn(),
  renameCategory: vi.fn(),
  deleteCategory: vi.fn(),
}))

const SPORT = { id: 3, name: 'Sport' }
const MARIAGE = { id: 1, name: 'Mariage' }

const noms = () => within(screen.getByRole('list', { name: 'Catégories' })).getAllByRole('listitem').map((li) => li.textContent)

describe('CategoriesAdmin (#50, scénario 35)', () => {
  beforeEach(() => {
    vi.mocked(listAdminCategories).mockReset().mockResolvedValue([SPORT, MARIAGE])
    vi.mocked(createCategory).mockReset()
    vi.mocked(renameCategory).mockReset()
    vi.mocked(deleteCategory).mockReset().mockResolvedValue(undefined)
  })

  afterEach(cleanup)

  it('liste les catégories par ordre alphabétique', async () => {
    render(<CategoriesAdmin token="jeton" />)

    await screen.findByRole('list', { name: 'Catégories' })
    expect(noms()[0]).toContain('Mariage')
    expect(noms()[1]).toContain('Sport')
    expect(listAdminCategories).toHaveBeenCalledWith('jeton')
  })

  it('ajoute une catégorie et vide le champ', async () => {
    vi.mocked(createCategory).mockResolvedValue({ id: 7, name: 'Drone' })
    render(<CategoriesAdmin token="jeton" />)

    const champ = await screen.findByLabelText('Nouvelle catégorie')
    expect(screen.getByRole('button', { name: 'Ajouter' })).toBeDisabled()
    fireEvent.change(champ, { target: { value: 'Drone' } })
    fireEvent.click(screen.getByRole('button', { name: 'Ajouter' }))

    expect(await screen.findByText('Drone')).toBeInTheDocument()
    expect(createCategory).toHaveBeenCalledWith('Drone', 'jeton')
    expect(champ).toHaveValue('')
    expect(noms()[0]).toContain('Drone')
  })

  it("affiche le refus d'un nom déjà utilisé", async () => {
    vi.mocked(createCategory).mockRejectedValue({ status: 409, message: 'Nom déjà utilisé' })
    render(<CategoriesAdmin token="jeton" />)

    fireEvent.change(await screen.findByLabelText('Nouvelle catégorie'), { target: { value: 'mariage' } })
    fireEvent.click(screen.getByRole('button', { name: 'Ajouter' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Nom déjà utilisé')
    expect(screen.getByLabelText('Nouvelle catégorie')).toHaveValue('mariage')
  })

  it('renomme une catégorie', async () => {
    vi.mocked(renameCategory).mockResolvedValue({ id: 3, name: 'Sports' })
    render(<CategoriesAdmin token="jeton" />)

    fireEvent.click(await screen.findByRole('button', { name: 'Renommer Sport' }))
    fireEvent.change(screen.getByLabelText('Nouveau nom de Sport'), { target: { value: 'Sports' } })
    fireEvent.click(screen.getByRole('button', { name: 'Enregistrer' }))

    expect(await screen.findByText('Sports')).toBeInTheDocument()
    expect(renameCategory).toHaveBeenCalledWith(3, 'Sports', 'jeton')
    expect(screen.queryByLabelText('Nouveau nom de Sport')).not.toBeInTheDocument()
  })

  it("annule le renommage sans appeler l'API", async () => {
    render(<CategoriesAdmin token="jeton" />)

    fireEvent.click(await screen.findByRole('button', { name: 'Renommer Sport' }))
    fireEvent.click(screen.getByRole('button', { name: 'Annuler' }))

    expect(screen.getByText('Sport')).toBeInTheDocument()
    expect(renameCategory).not.toHaveBeenCalled()
  })

  it('supprime après avertissement et confirmation', async () => {
    render(<CategoriesAdmin token="jeton" />)

    fireEvent.click(await screen.findByRole('button', { name: 'Supprimer Sport' }))
    expect(screen.getByText(/retirée des créateurs et des prestations/)).toBeInTheDocument()
    expect(deleteCategory).not.toHaveBeenCalled()
    fireEvent.click(screen.getByRole('button', { name: 'Confirmer la suppression' }))

    await waitFor(() => expect(screen.queryByText('Sport')).not.toBeInTheDocument())
    expect(screen.getByText('Mariage')).toBeInTheDocument()
    expect(deleteCategory).toHaveBeenCalledWith(3, 'jeton')
  })

  it("garde la catégorie et affiche l'erreur si la suppression échoue", async () => {
    vi.mocked(deleteCategory).mockRejectedValue({ status: 404, message: 'Catégorie introuvable' })
    render(<CategoriesAdmin token="jeton" />)

    fireEvent.click(await screen.findByRole('button', { name: 'Supprimer Sport' }))
    fireEvent.click(screen.getByRole('button', { name: 'Confirmer la suppression' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Catégorie introuvable')
    expect(screen.getByText(/Supprimer « Sport »/)).toBeInTheDocument()
  })

  it("affiche l'erreur de chargement", async () => {
    vi.mocked(listAdminCategories).mockRejectedValue({ status: 500, message: 'Erreur serveur (500).' })
    render(<CategoriesAdmin token="jeton" />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Erreur serveur (500).')
    expect(screen.queryByLabelText('Nouvelle catégorie')).not.toBeInTheDocument()
  })
})
