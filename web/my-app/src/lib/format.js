import i18n from '@/i18n'

/**
 * Formats localisés via Intl (skill i18n-rtl).
 * Chiffres latins partout, y compris en arabe (numberingSystem 'latn'), pour rester cohérent.
 * Fuseau par défaut du tenant : Africa/Casablanca.
 */
const LOCALES = { fr: 'fr-MA', ar: 'ar-MA', en: 'en-GB' }
export const DEFAULT_TZ = 'Africa/Casablanca'

const locale = () => LOCALES[i18n.language] ?? 'fr-MA'

export function formatMoney(amount, currency = 'MAD') {
  return new Intl.NumberFormat(locale(), {
    style: 'currency',
    currency,
    numberingSystem: 'latn',
  }).format(amount)
}

export function formatNumber(value, options = {}) {
  return new Intl.NumberFormat(locale(), { numberingSystem: 'latn', ...options }).format(value)
}

export function formatDate(iso, options = { dateStyle: 'medium' }, timeZone = DEFAULT_TZ) {
  if (!iso) return '—'
  return new Intl.DateTimeFormat(locale(), { numberingSystem: 'latn', timeZone, ...options }).format(
    new Date(iso),
  )
}

export function formatTime(iso, timeZone = DEFAULT_TZ) {
  return formatDate(iso, { hour: '2-digit', minute: '2-digit' }, timeZone)
}

/** Nombre de jours entre maintenant et une date (négatif si dépassée). */
export function daysUntil(iso) {
  return Math.ceil((new Date(iso).getTime() - Date.now()) / 86_400_000)
}

/** Initiales d'un nom (« Youssef Amrani » → « YA »). */
export const initials = (name = '') =>
  name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((p) => p[0].toUpperCase())
    .join('')
