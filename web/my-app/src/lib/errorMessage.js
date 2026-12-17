import i18n from '@/i18n'

/**
 * Message traduit pour une ApiError (ProblemDetail du backend) :
 * 1. clé errors.<code> si elle existe (codes stables : STALE_VERSION, LICENSE_EXPIRED…) ;
 * 2. sinon un message générique par statut HTTP (403, 404, 409, 422, 429, 5xx) ;
 * 3. sinon le `detail` renvoyé par le serveur.
 */
const GENERIC_CODES = ['BUSINESS_RULE', 'CONFLICT', 'INVALID_TRANSITION']

export function errorMessage(error) {
  if (!error) return i18n.t('errors.generic')
  // Codes génériques : le `detail` du serveur est plus précis que notre libellé (ex. motif d'une règle métier).
  if (GENERIC_CODES.includes(error.code) && error.detail) return error.detail
  const key = `errors.${error.code}`
  if (error.code && i18n.exists(key)) {
    const vars = { ...error.extra }
    if (vars.metric) vars.metric = i18n.t(`quota.${vars.metric}`, { defaultValue: vars.metric })
    return i18n.t(key, vars)
  }
  const byStatus = { 0: 'NETWORK_ERROR', 401: 'UNAUTHENTICATED', 403: 'FORBIDDEN', 404: 'NOT_FOUND', 409: 'CONFLICT', 429: 'TOO_MANY_REQUESTS' }
  if (error.detail && (error.status === 422 || error.status === 409)) return error.detail
  if (byStatus[error.status]) return i18n.t(`errors.${byStatus[error.status]}`)
  if (error.status >= 500) return i18n.t('errors.SERVER_ERROR')
  return error.detail || i18n.t('errors.generic')
}

/**
 * Traduit un message de formulaire : clé i18n (validation côté client) ou texte brut
 * renvoyé par le serveur (VALIDATION_ERROR : errors { champ: message }).
 */
export function fieldMessage(message) {
  if (!message) return undefined
  return /^[a-z]+(\.[A-Za-z_]+)+$/.test(message) && i18n.exists(message) ? i18n.t(message) : message
}
