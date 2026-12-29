// Module API — avis et notes du client connecté (#45)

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
  return res.status === 204 ? null : res.json()
}

/** { reviews: [Review, ...], reviewable: [{ bookingId, creatorId, completedAt, reviewDeadline }, ...] } */
export async function getMyReviews(token) {
  const res = await fetch(apiUrl('/api/reviews/mine'), { headers: headers(token) })
  return handleResponse(res, 'Impossible de charger vos avis.')
}

/**
 * Avis reçus par le créateur connecté (#179) :
 * { averageRating, count, averageResponseHours, reviews: [{ id, rating, comment, createdAt, updatedAt }, ...] }.
 * averageRating et averageResponseHours valent null sans donnée.
 */
export async function getReceivedReviews(token) {
  const res = await fetch(apiUrl('/api/reviews/received'), { headers: headers(token) })
  return handleResponse(res, 'Impossible de charger vos avis.')
}

/** review : { bookingId, rating (1 à 5), comment } */
export async function createReview(review, token) {
  const res = await fetch(apiUrl('/api/reviews'), {
    method: 'POST',
    headers: headers(token, true),
    body: JSON.stringify(review),
  })
  return handleResponse(res, "Impossible d'enregistrer votre avis.")
}

/** review : { rating (1 à 5), comment } */
export async function updateReview(reviewId, review, token) {
  const res = await fetch(apiUrl(`/api/reviews/${encodeURIComponent(reviewId)}`), {
    method: 'PUT',
    headers: headers(token, true),
    body: JSON.stringify(review),
  })
  return handleResponse(res, 'Impossible de modifier votre avis.')
}

export async function deleteReview(reviewId, token) {
  const res = await fetch(apiUrl(`/api/reviews/${encodeURIComponent(reviewId)}`), {
    method: 'DELETE',
    headers: headers(token),
  })
  return handleResponse(res, 'Impossible de supprimer votre avis.')
}
