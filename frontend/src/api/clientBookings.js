// Module API — réservations du client connecté (#34), « Mes réservations »

import { apiUrl } from './baseUrl'
import { readProblemMessage } from './problemDetail'

function headers(token) {
  return token ? { Authorization: `Bearer ${token}` } : {}
}

async function handleResponse(res, fallback) {
  if (!res.ok) throw { status: res.status, message: await readProblemMessage(res, fallback) }
  return res.status === 204 ? null : res.json()
}

/** [BookingView, ...], triées par créneau croissant, sans créneau en dernier. */
export async function getClientBookings(token) {
  const res = await fetch(apiUrl('/api/bookings/client'), { headers: headers(token) })
  return handleResponse(res, 'Impossible de charger vos réservations.')
}

/** En attente/Confirmée → Annulée (#35) ; gratuite à 48 h ou plus du créneau, sinon tardive. */
export async function cancelBooking(bookingId, token) {
  const res = await fetch(apiUrl(`/api/bookings/${encodeURIComponent(bookingId)}/cancel`), {
    method: 'POST',
    headers: headers(token),
  })
  return handleResponse(res, 'Impossible d’annuler cette réservation.')
}
