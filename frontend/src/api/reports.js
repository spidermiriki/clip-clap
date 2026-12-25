// Module API — signalements d'un média ou d'un avis (#46)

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

/** report : { targetType: 'MEDIA' | 'REVIEW', targetId, reason (facultatif) } */
export async function createReport(report, token) {
  const res = await fetch(apiUrl('/api/reports'), {
    method: 'POST',
    headers: headers(token, true),
    body: JSON.stringify(report),
  })
  return handleResponse(res, "Le signalement n'a pas pu être envoyé.")
}

/** Back-office : [{ targetType, targetId, preview, mediaType, reportCount, reasons, lastReportedAt }, ...] */
export async function listReportedContents(token) {
  const res = await fetch(apiUrl('/api/admin/reports'), { headers: headers(token) })
  return handleResponse(res, 'Impossible de charger les contenus signalés.')
}

async function traiter(targetType, targetId, action, token, fallback) {
  const res = await fetch(apiUrl(`/api/admin/reports/${targetType}/${targetId}/${action}`), {
    method: 'POST',
    headers: headers(token),
  })
  if (!res.ok) throw { status: res.status, message: await readProblemMessage(res, fallback) }
  return null
}

/** Back-office (#48, scénario 33) : supprime le contenu et clôture ses signalements. */
export function deleteReportedContent(targetType, targetId, token) {
  return traiter(targetType, targetId, 'delete-content', token, "Le contenu n'a pas pu être supprimé.")
}

/** Back-office (#48, scénario 34) : lève les signalements, le contenu est conservé. */
export function dismissReports(targetType, targetId, token) {
  return traiter(targetType, targetId, 'dismiss', token, "Le signalement n'a pas pu être levé.")
}
