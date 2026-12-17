/**
 * Reporte les erreurs de champ du serveur (400 VALIDATION_ERROR → errors { champ: message })
 * sous les champs du formulaire react-hook-form.
 * @param {import('@/api/errors').ApiError} error
 * @param {Function} setError setError de react-hook-form
 * @param {Record<string,string>} [fieldMap] correspondance champ serveur → champ du formulaire (ex. 'address.city' → 'city')
 * @returns {boolean} true si au moins une erreur a été placée sous un champ
 */
export function applyServerErrors(error, setError, fieldMap = {}) {
  const entries = Object.entries(error?.errors ?? {})
  entries.forEach(([field, message]) => setError(fieldMap[field] ?? field, { type: 'server', message }))
  return entries.length > 0
}
