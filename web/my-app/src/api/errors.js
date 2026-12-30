/**
 * Erreur d'API normalisée.
 * Le backend renvoie des ProblemDetail (RFC 9457) avec une propriété `code` stable :
 * { status, title, detail, code, errors?: { champ: message }, metric?, limit? }.
 */
export class ApiError extends Error {
  constructor({ status, code, detail, errors, extra, correlationId }) {
    super(detail || code)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.detail = detail
    this.errors = errors ?? {}
    this.extra = extra ?? {} // propriétés additionnelles (ex. metric et limit pour QUOTA_EXCEEDED)
    this.correlationId = correlationId
  }
}

/** Convertit une erreur axios (ou réseau) en ApiError. */
export function toApiError(error) {
  if (error instanceof ApiError) return error
  const res = error?.response
  const correlationId = error?.config?.headers?.['X-Correlation-Id'] ?? res?.headers?.['x-correlation-id']
  if (!res) return new ApiError({ status: 0, code: 'NETWORK_ERROR', detail: error?.message, correlationId })
  const body = res.data && typeof res.data === 'object' ? res.data : {}
  const { code, detail, title, errors, status: _status, type: _type, instance: _instance, ...extra } = body
  const retryAfter = Number(res.headers?.['retry-after'])
  if (Number.isFinite(retryAfter) && retryAfter > 0) extra.retryAfter = retryAfter
  return new ApiError({
    status: res.status,
    code: code ?? `HTTP_${res.status}`,
    detail: detail ?? title,
    errors,
    extra,
    correlationId,
  })
}
