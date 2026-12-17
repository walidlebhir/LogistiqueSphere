import { create } from 'zustand'

/**
 * Session d'authentification (skill api-client) :
 * - accessToken : en mémoire uniquement (jamais localStorage) ;
 * - refreshToken : sessionStorage en attendant un cookie HttpOnly posé par le backend ;
 * - user : GET /api/v1/auth/me ;
 * - memberships : GET /api/v1/tenants/mine → [{ tenantId, name, tenantStatus, role, membershipStatus }] ;
 * - customer : GET /api/v1/customers/me (profil client, null si absent) → type INDIVIDUAL / BUSINESS,
 *   organizationRole OWNER / MEMBER, membershipStatus ACTIVE / REMOVED, organisation.
 */
const REFRESH_KEY = 'ls.refresh'

export const useAuthStore = create((set) => ({
  accessToken: null,
  refreshToken: sessionStorage.getItem(REFRESH_KEY),
  user: null,
  memberships: [],
  customer: null,

  setTokens: (accessToken, refreshToken) => {
    if (refreshToken) sessionStorage.setItem(REFRESH_KEY, refreshToken)
    set({ accessToken, refreshToken: refreshToken ?? sessionStorage.getItem(REFRESH_KEY) })
  },
  setUser: (user) => set({ user }),
  setMemberships: (memberships) => set({ memberships }),
  setCustomer: (customer) => set({ customer }),
  clear: () => {
    sessionStorage.removeItem(REFRESH_KEY)
    set({ accessToken: null, refreshToken: null, user: null, memberships: [], customer: null })
  },
}))

/** Appartenances utilisables (invitation acceptée). */
export const activeMemberships = (memberships) => memberships.filter((m) => m.membershipStatus === 'ACTIVE')

/** Client professionnel actif (OWNER ou MEMBER non retiré) : accès à l'espace pro. */
export const isActiveBusinessCustomer = (customer) =>
  customer?.type === 'BUSINESS' && customer?.membershipStatus !== 'REMOVED'
