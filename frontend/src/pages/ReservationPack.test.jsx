import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { getCreatorProfile } from '../api/catalog'
import { getAvailableSlots } from '../api/availability'
import { createBookingPack } from '../api/bookings'
import ReservationPack from './ReservationPack'

const auth = vi.hoisted(() => ({ token: 'jeton' }))
vi.mock('react-oidc-context', () => ({ useAuth: () => ({ user: { access_token: auth.token } }) }))
vi.mock('../api/catalog', () => ({ getCreatorProfile: vi.fn() }))
vi.mock('../api/availability', () => ({ getAvailableSlots: vi.fn() }))
vi.mock('../api/bookings', () => ({ createBookingPack: vi.fn() }))

const PROFIL = {
  userId: 3,
  displayName: 'Clara Lecomte',
  offerings: [
    {
      id: 5,
      name: 'Reportage mariage',
      durationMinutes: 60,
      basePrice: 100,
      options: [{ id: 9, name: 'Drone', extraPrice: 20 }],
    },
  ],
}

const CRENEAU_1 = { id: 7, start: '2027-04-02T09:00:00+02:00', end: '2027-04-02T10:00:00+02:00' }
const CRENEAU_2 = { id: 8, start: '2027-04-02T11:00:00+02:00', end: '2027-04-02T12:00:00+02:00' }

function page(url = '/createurs/3/reserver-pack') {
  return (
    <MemoryRouter initialEntries={[url]}>
      <Routes>
        <Route path="/createurs/:userId" element={<p>Profil</p>} />
        <Route path="/createurs/:userId/reserver-pack" element={<ReservationPack />} />
      </Routes>
    </MemoryRouter>
  )
}

function renderPage() {
  return render(page())
}

describe('ReservationPack (#41, scénarios 25 et 26)', () => {
  beforeEach(() => {
    auth.token = 'jeton'
    vi.mocked(getCreatorProfile).mockReset().mockResolvedValue(PROFIL)
    vi.mocked(getAvailableSlots).mockReset().mockResolvedValue([CRENEAU_1, CRENEAU_2])
    vi.mocked(createBookingPack).mockReset()
  })

  afterEach(cleanup)

  async function choisirPrestationEtDate() {
    renderPage()
    fireEvent.change(await screen.findByRole('combobox'), { target: { value: '5' } })
    fireEvent.change(screen.getByLabelText('Date'), { target: { value: '2027-04-02' } })
    await screen.findAllByRole('button', { name: /09:00|11:00/ })
  }

  it('désactive « Envoyer le pack » tant que moins de deux créneaux sont choisis', async () => {
    await choisirPrestationEtDate()
    expect(screen.getByRole('button', { name: 'Envoyer le pack' })).toBeDisabled()

    fireEvent.click(screen.getByRole('button', { name: /09:00/ }))

    expect(screen.getByRole('button', { name: 'Envoyer le pack' })).toBeDisabled()
  })

  it('ajoute les créneaux choisis à la liste et permet de les retirer', async () => {
    await choisirPrestationEtDate()

    fireEvent.click(screen.getByRole('button', { name: /09:00/ }))
    fireEvent.click(screen.getByRole('button', { name: /11:00/ }))

    expect(screen.getByRole('button', { name: 'Envoyer le pack' })).toBeEnabled()
    expect(screen.getAllByRole('button', { name: 'Retirer' })).toHaveLength(2)

    fireEvent.click(screen.getAllByRole('button', { name: 'Retirer' })[0])

    expect(screen.getAllByRole('button', { name: 'Retirer' })).toHaveLength(1)
    expect(screen.getByRole('button', { name: 'Envoyer le pack' })).toBeDisabled()
  })

  it('affiche le total avec 5 % de réduction pour 2 créneaux, options comprises (#43, scénario 25)', async () => {
    await choisirPrestationEtDate()

    fireEvent.click(screen.getByRole('button', { name: /09:00/ }))
    fireEvent.click(screen.getByRole('button', { name: /11:00/ }))

    expect(screen.getByText(/Sous-total : 200,00\s€/)).toBeInTheDocument()
    expect(screen.getByText(/Réduction pack \(5 %\) : − 10,00\s€/)).toBeInTheDocument()
    expect(screen.getByText(/Total : 190,00\s€/)).toBeInTheDocument()
    fireEvent.click(screen.getByRole('checkbox', { name: /Drone/ }))
    expect(screen.getByText(/Total : 228,00\s€/)).toBeInTheDocument()
  })

  it('passe à 10 % de réduction dès 4 créneaux (#43, scénario 26)', async () => {
    vi.mocked(getAvailableSlots).mockResolvedValue([9, 11, 13, 15].map((heure, index) => ({
      id: index + 1,
      start: `2027-04-02T${String(heure).padStart(2, '0')}:00:00+02:00`,
      end: `2027-04-02T${String(heure + 1).padStart(2, '0')}:00:00+02:00`,
    })))
    await choisirPrestationEtDate()

    for (const heure of ['09:00 –', '11:00 –', '13:00 –']) {
      fireEvent.click(screen.getByRole('button', { name: new RegExp(heure) }))
    }
    expect(screen.getByText(/Total : 285,00\s€/)).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: /15:00 –/ }))
    expect(screen.getByText(/Réduction pack \(10 %\) : − 40,00\s€/)).toBeInTheDocument()
    expect(screen.getByText(/Total : 360,00\s€/)).toBeInTheDocument()
  })

  it("n'affiche aucune réduction pour un seul créneau (#43)", async () => {
    await choisirPrestationEtDate()
    fireEvent.click(screen.getByRole('button', { name: /09:00/ }))

    expect(screen.queryByText(/Réduction pack/)).not.toBeInTheDocument()
    expect(screen.getByText(/Total : 100,00\s€/)).toBeInTheDocument()
  })

  it('envoie le pack choisi et affiche le statut En attente', async () => {
    vi.mocked(createBookingPack).mockResolvedValue([
      { id: 1, status: 'EN_ATTENTE' },
      { id: 2, status: 'EN_ATTENTE' },
    ])
    await choisirPrestationEtDate()
    fireEvent.click(screen.getByRole('button', { name: /09:00/ }))
    fireEvent.click(screen.getByRole('button', { name: /11:00/ }))

    fireEvent.click(screen.getByRole('button', { name: 'Envoyer le pack' }))

    expect(await screen.findByText('Statut : En attente')).toBeInTheDocument()
    expect(createBookingPack).toHaveBeenCalledWith(
      { offeringId: 5, slotIds: [7, 8], optionIds: [] },
      'jeton',
    )
  })

  it('affiche le refus du backend (par exemple un créneau redevenu indisponible)', async () => {
    vi.mocked(createBookingPack).mockRejectedValue({ status: 409, message: "Ce créneau n'est plus réservable." })
    await choisirPrestationEtDate()
    fireEvent.click(screen.getByRole('button', { name: /09:00/ }))
    fireEvent.click(screen.getByRole('button', { name: /11:00/ }))

    fireEvent.click(screen.getByRole('button', { name: 'Envoyer le pack' }))

    expect(await screen.findByRole('alert')).toHaveTextContent("Ce créneau n'est plus réservable.")
  })

  it('vide les créneaux et les options choisis quand la prestation change (#138)', async () => {
    vi.mocked(getCreatorProfile).mockResolvedValue({
      ...PROFIL,
      offerings: [...PROFIL.offerings, { id: 6, name: 'Portrait', durationMinutes: 60, basePrice: 80, options: [] }],
    })
    await choisirPrestationEtDate()
    fireEvent.click(screen.getByRole('button', { name: /09:00/ }))
    fireEvent.click(screen.getByRole('checkbox', { name: /Drone/ }))

    fireEvent.change(screen.getByRole('combobox'), { target: { value: '6' } })
    expect(screen.getByText("Aucun créneau choisi pour l'instant.")).toBeInTheDocument()

    fireEvent.change(screen.getByRole('combobox'), { target: { value: '5' } })
    expect(screen.getByRole('checkbox', { name: /Drone/ })).not.toBeChecked()
  })

  it('garde les créneaux choisis quand la date change ou que le jeton est renouvelé (#138)', async () => {
    const { rerender } = renderPage()
    fireEvent.change(await screen.findByRole('combobox'), { target: { value: '5' } })
    fireEvent.change(screen.getByLabelText('Date'), { target: { value: '2027-04-02' } })
    fireEvent.click(await screen.findByRole('button', { name: /09:00/ }))

    fireEvent.change(screen.getByLabelText('Date'), { target: { value: '2027-04-03' } })
    auth.token = 'jeton-renouvele'
    rerender(page())
    await vi.waitFor(() => expect(getAvailableSlots).toHaveBeenCalledWith('3', '2027-04-03', '5', 'jeton-renouvele'))

    expect(screen.getAllByRole('button', { name: 'Retirer' })).toHaveLength(1)
  })
})
