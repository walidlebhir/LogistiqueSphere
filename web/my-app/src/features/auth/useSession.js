import { useQueryClient } from '@tanstack/react-query'
import { authApi, customerApi } from '@/api/endpoints'
import { http } from '@/api/http'
import { activeMemberships, isActiveBusinessCustomer, useAuthStore } from '@/stores/authStore'

/** Page d'accueil d'un membre selon son rôle (le chauffeur arrive sur sa journée). */
export const homePathOf = (m) => `/t/${m.tenantId}/${m.role === 'DRIVER' ? 'my-day' : 'dashboard'}`

/** Accueil de l'espace client professionnel (B2B). */
export const PRO_HOME = '/pro/dashboard'

/**
 * Destination après connexion :
 * - client professionnel sans espace transporteur → espace pro ;
 * - l'unique espace transporteur actif ;
 * - sinon la page de choix (plusieurs espaces, invitation à accepter, ou transporteur + client pro).
 */
export function landingPath(memberships, customer = useAuthStore.getState().customer) {
  const active = activeMemberships(memberships)
  const pro = isActiveBusinessCustomer(customer)
  if (pro && memberships.length === 0) return PRO_HOME
  if (customer?.type === 'INDIVIDUAL' && memberships.length === 0) return '/marketplace/my-shipments'
  if (!pro && customer?.type !== 'INDIVIDUAL' && active.length === 1 && active.length === memberships.length) return homePathOf(active[0])
  return '/espaces'
}

/** Restauration de session en cours (partagée entre les appels concurrents). */
let restoring = null

/** Opérations de session : connexion, activation, restauration après rechargement, déconnexion. */
export function useSession() {
  const queryClient = useQueryClient()
  const { setTokens, setUser, setMemberships, setCustomer, clear } = useAuthStore.getState()

  /**
   * Profil (GET /auth/me), appartenances transporteur (GET /tenants/mine) et profil client
   * (GET /customers/me, null si absent) : sources des rôles côté front, jamais le JWT.
   */
  async function loadProfile() {
    const [user, memberships, customer] = await Promise.all([authApi.me(), authApi.myTenants(), customerApi.me()])
    setUser(user)
    setMemberships(memberships)
    setCustomer(customer)
    return memberships
  }

  async function startSession(tokens) {
    setTokens(tokens.accessToken, tokens.refreshToken)
    return loadProfile()
  }

  const login = async (email, password) => startSession(await authApi.login(email, password))
  const activate = async (body) => startSession(await authApi.activate(body))

  /**
   * Après un rechargement : refresh (rotation du jeton) puis profil. Une seule restauration à la fois :
   * en développement, React StrictMode monte deux fois RequireAuth ; un second refresh avec le même jeton
   * (déjà consommé par la rotation) serait refusé et viderait la session.
   */
  function restore() {
    restoring ??= (async () => {
      try {
        const { refreshToken } = useAuthStore.getState()
        const { data } = await http.post('/api/v1/auth/refresh', { refreshToken })
        await startSession(data)
      } catch {
        clear()
      }
    })().finally(() => {
      restoring = null
    })
    return restoring
  }

  async function logout() {
    const { refreshToken } = useAuthStore.getState()
    try {
      if (refreshToken) await authApi.logout(refreshToken)
    } catch {
      /* session déjà invalide côté serveur : on nettoie quand même */
    } finally {
      clear()
      queryClient.clear() // aucune donnée du tenant ne doit survivre à la session
    }
  }

  return { login, activate, restore, logout, loadProfile }
}
