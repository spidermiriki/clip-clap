// Module API — back-office administrateur : validation des comptes créateurs (#33), catégories (#50)

import { apiUrl } from './baseUrl'
import { readProblemMessage } from './problemDetail'

function headers(token, json = false) {
  return {
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
    ...(json ? { 'Content-Type': 'application/json' } : {}),
  }
}

async function handleResponse(res, fallback) {
  if (!res.ok) throw { status: res.status, message: await readProblemMessage(res, fallback) }
  return res.json()
}

/**
 * Statistiques de la plateforme (#52) : { usersByRole, suspendedUsers, bookingsByStatus, creatorsByValidation }.
 * Chaque section contient toutes ses clés, à 0 si besoin.
 */
export async function getAdminStats(token) {
  const res = await fetch(apiUrl('/api/admin/stats'), { headers: headers(token) })
  return handleResponse(res, 'Impossible de charger les statistiques.')
}

export async function listPendingCreators(token) {
  const res = await fetch(apiUrl('/api/admin/creators?status=PENDING'), { headers: headers(token) })
  return handleResponse(res, 'Impossible de charger les comptes en attente.')
}

export async function validateCreator(userId, token) {
  const res = await fetch(apiUrl(`/api/admin/creators/${userId}/validate`), { method: 'POST', headers: headers(token) })
  return handleResponse(res, 'Impossible de valider ce compte.')
}

export async function rejectCreator(userId, reason, token) {
  const res = await fetch(apiUrl(`/api/admin/creators/${userId}/reject`), {
    method: 'POST',
    headers: headers(token, true),
    body: JSON.stringify({ reason }),
  })
  return handleResponse(res, 'Impossible de refuser ce compte.')
}

// Catégories de prestation (#50, scénario 35)

export async function listAdminCategories(token) {
  const res = await fetch(apiUrl('/api/admin/categories'), { headers: headers(token) })
  return handleResponse(res, 'Impossible de charger les catégories.')
}

export async function createCategory(name, token) {
  const res = await fetch(apiUrl('/api/admin/categories'), {
    method: 'POST',
    headers: headers(token, true),
    body: JSON.stringify({ name }),
  })
  return handleResponse(res, "Impossible d'ajouter cette catégorie.")
}

export async function renameCategory(id, name, token) {
  const res = await fetch(apiUrl(`/api/admin/categories/${id}`), {
    method: 'PUT',
    headers: headers(token, true),
    body: JSON.stringify({ name }),
  })
  return handleResponse(res, 'Impossible de renommer cette catégorie.')
}

export async function deleteCategory(id, token) {
  const res = await fetch(apiUrl(`/api/admin/categories/${id}`), { method: 'DELETE', headers: headers(token) })
  if (!res.ok) throw { status: res.status, message: await readProblemMessage(res, 'Impossible de supprimer cette catégorie.') }
}

// Comptes utilisateurs (#174, scénario 39)

/** Tous les comptes : [{ id, email, role, suspended, createdAt }], du plus récent au plus ancien. */
export async function listUsers(token) {
  const res = await fetch(apiUrl('/api/admin/users'), { headers: headers(token) })
  return handleResponse(res, 'Impossible de charger les comptes.')
}

async function changerSuspension(id, action, fallback, token) {
  const res = await fetch(apiUrl(`/api/admin/users/${id}/${action}`), { method: 'POST', headers: headers(token) })
  if (!res.ok) throw { status: res.status, message: await readProblemMessage(res, fallback) }
}

export function suspendUser(id, token) {
  return changerSuspension(id, 'suspend', 'Impossible de suspendre ce compte.', token)
}

export function reactivateUser(id, token) {
  return changerSuspension(id, 'reactivate', 'Impossible de réactiver ce compte.', token)
}
