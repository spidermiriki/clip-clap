import { afterEach, describe, expect, it, vi } from 'vitest'
import { getClientBookings } from './clientBookings'

function reponse(status, body) {
  return { ok: status < 400, status, json: async () => body }
}

describe('clientBookings (#34)', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('charge mes réservations avec le jeton', async () => {
    const corps = [{ id: 12, status: 'EN_ATTENTE' }]
    const fetchMock = vi.fn(async () => reponse(200, corps))
    vi.stubGlobal('fetch', fetchMock)

    expect(await getClientBookings('jeton')).toEqual(corps)
    const [url, options] = fetchMock.mock.calls[0]
    expect(url).toBe('/api/bookings/client')
    expect(options.method).toBeUndefined()
    expect(options.headers.Authorization).toBe('Bearer jeton')
  })

  it('se rabat sur le titre, puis sur le message par défaut', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => reponse(403, { title: 'Non authentifié' })))
    await expect(getClientBookings('jeton')).rejects.toEqual({ status: 403, message: 'Non authentifié' })

    vi.stubGlobal('fetch', vi.fn(async () => ({ ok: false, status: 500, json: async () => { throw new Error('pas de JSON') } })))
    await expect(getClientBookings('jeton'))
      .rejects.toEqual({ status: 500, message: 'Impossible de charger vos réservations.' })
  })
})
