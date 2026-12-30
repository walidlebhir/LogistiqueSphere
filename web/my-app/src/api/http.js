import axios from 'axios'
import { env } from '@/config/env'
import { useAuthStore } from '@/stores/authStore'
import { toApiError } from './errors'
import { mockAdapter } from './mock/adapter'
import i18n from '@/i18n'

/**
 * Instance axios unique de l'application.
 * - En mode simulé (VITE_USE_MOCK=true), un adaptateur local répond à la place du backend :
 *   les écrans et les services d'API sont identiques dans les deux modes.
 * - Intercepteurs : Authorization, X-Correlation-Id, Accept-Language, refresh mutualisé, ProblemDetail.
 */
export const http = axios.create({
  baseURL: env.apiUrl,
  timeout: 15000,
  headers: { 'Content-Type': 'application/json' },
  ...(env.useMock ? { adapter: mockAdapter } : {}),
})

/** Client « nu » utilisé pour le refresh (évite de reboucler dans les intercepteurs). */
const authClient = axios.create({
  baseURL: env.apiUrl,
  timeout: 15000,
  ...(env.useMock ? { adapter: mockAdapter } : {}),
})

// --- Requête : en-têtes transverses -----------------------------------------
http.interceptors.request.use((config) => {
  const { accessToken } = useAuthStore.getState()
  if (accessToken && !config.skipAuth) config.headers.Authorization = `Bearer ${accessToken}`
  // RG-TR-44 : un identifiant de corrélation par requête, affiché au support en cas d'erreur.
  config.headers['X-Correlation-Id'] = crypto.randomUUID()
  config.headers['Accept-Language'] = i18n.language || 'fr'
  return config
})

// --- Réponse : refresh mutualisé sur 401 puis normalisation des erreurs ------
/** Une seule promesse de refresh partagée par toutes les requêtes en vol. */
let refreshPromise = null

async function refreshSession() {
  const { refreshToken, setTokens, clear } = useAuthStore.getState()
  if (!refreshToken) throw new Error('NO_REFRESH_TOKEN')
  try {
    const { data } = await authClient.post('/api/v1/auth/refresh', { refreshToken })
    setTokens(data.accessToken, data.refreshToken)
    return data.accessToken
  } catch (e) {
    clear() // refresh refusé : la session est terminée
    throw e
  }
}

http.interceptors.response.use(
  (response) => response,
  async (error) => {
    const original = error.config
    // Pas de refresh pour les appels qui établissent eux-mêmes la session.
    const isAuthCall = /\/auth\/(login|refresh|logout|activate)$/.test(original?.url ?? '')
    if (error.response?.status === 401 && original && !original._retried && !isAuthCall && !original.skipAuth) {
      original._retried = true
      try {
        refreshPromise ??= refreshSession().finally(() => {
          refreshPromise = null
        })
        const token = await refreshPromise
        original.headers.Authorization = `Bearer ${token}`
        return http(original)
      } catch {
        // Le store vidé déclenche la redirection vers /login via RequireAuth.
      }
    }
    return Promise.reject(toApiError(error))
  },
)

/** Raccourci : renvoie directement `data`. */
export const unwrap = (promise) => promise.then((r) => r.data)
