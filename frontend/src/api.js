import { apiUrl } from './api/baseUrl'

// Client API centralisé : évite de dupliquer la construction du header Authorization
// et le parsing JSON à chaque appel fetch (#11).
async function request(path, { method = 'GET', token, body } = {}) {
  const response = await fetch(apiUrl(path), {
    method,
    headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}),
    },
    body: body !== undefined ? JSON.stringify(body) : undefined,
  })
  if (!response.ok) {
    // status et title (ProblemDetail) permettent de reconnaître une erreur précise, par exemple
    // le 403 « Compte suspendu » (#174) ; le message reste le même pour les appelants existants
    const problem = await response.json().catch(() => null)
    throw Object.assign(new Error(`Erreur ${response.status}`), { status: response.status, title: problem?.title })
  }
  return response.status === 204 ? null : response.json()
}

export function getJson(path, token) {
  return request(path, { token })
}

export function postJson(path, body, token) {
  return request(path, { method: 'POST', token, body })
}
