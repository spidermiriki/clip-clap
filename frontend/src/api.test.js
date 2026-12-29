import { afterEach, describe, expect, it, vi } from 'vitest'
import { getJson } from './api'

describe('api.js — erreurs (#174)', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('joint le statut et le titre ProblemDetail à l’erreur, sans changer son message', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify({ title: 'Compte suspendu', status: 403 }), { status: 403 })))

    await expect(getJson('/api/users/me', 'jeton')).rejects.toMatchObject({
      message: 'Erreur 403', status: 403, title: 'Compte suspendu',
    })
  })

  it('reste utilisable si le corps de l’erreur n’est pas du JSON', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => new Response('panne', { status: 502 })))

    await expect(getJson('/api/users/me', 'jeton')).rejects.toMatchObject({ message: 'Erreur 502', status: 502, title: undefined })
  })
})
