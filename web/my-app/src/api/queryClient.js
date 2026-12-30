import { QueryClient } from '@tanstack/react-query'

/**
 * Cache des données serveur (TanStack Query).
 * Pas de nouvel essai sur une erreur 4xx ; deux essais au plus sur réseau / 5xx, pour les lectures.
 */
export const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 30_000,
      refetchOnWindowFocus: false,
      retry: (count, error) => !(error?.status >= 400 && error?.status < 500) && count < 2,
    },
    mutations: { retry: false },
  },
})

/** Clés de cache préfixées par le tenant : changer de tenant = removeQueries(['tenant']). */
export const keys = {
  tenant: (t) => ['tenant', t, 'info'],
  overview: (t, date) => ['tenant', t, 'overview', date ?? 'today'],
  pickupPlanning: (t, params) => ['tenant', t, 'pickup-planning', params ?? {}],
  missions: (t, params) => ['tenant', t, 'missions', params ?? {}],
  mission: (t, id) => ['tenant', t, 'missions', 'one', id],
  myMissions: (t, params) => ['tenant', t, 'my-missions', params ?? {}],
  myMissionNotifications: (t) => ['tenant', t, 'my-mission-notifications'],
  driverMe: (t) => ['tenant', t, 'drivers', 'me'],
  vehicles: (t, params) => ['tenant', t, 'vehicles', params ?? {}],
  documentAlerts: (t) => ['tenant', t, 'vehicles', 'alerts'],
  drivers: (t, params) => ['tenant', t, 'drivers', params ?? {}],
  licenseAlerts: (t) => ['tenant', t, 'drivers', 'alerts'],
  sites: (t) => ['tenant', t, 'sites'],
  zones: (t) => ['tenant', t, 'zones'],
  profile: (t) => ['tenant', t, 'profile'],
  employees: (t) => ['tenant', t, 'employees'],
  incidents: (t, params) => ['tenant', t, 'incidents', params ?? {}],
  usage: (t) => ['tenant', t, 'usage'],
  audit: (t, params) => ['tenant', t, 'audit', params ?? {}],
  offers: (t) => ['tenant', t, 'offers'],
  rateCards: (t, offerId) => ['tenant', t, 'offers', offerId, 'rate-cards'],
  carrierBookings: (t, params) => ['tenant', t, 'bookings', params ?? {}],
  // Marketplace publique : indépendante du tenant et de l'utilisateur.
  catalog: (params) => ['catalog', 'carriers', params ?? {}],
  catalogCarrier: (id) => ['catalog', 'carrier', id],
}

/** Préfixes pour invalider toute une famille (toutes les listes de véhicules, etc.). */
export const all = {
  vehicles: (t) => ['tenant', t, 'vehicles'],
  drivers: (t) => ['tenant', t, 'drivers'],
  pickupPlanning: (t) => ['tenant', t, 'pickup-planning'],
  missions: (t) => ['tenant', t, 'missions'],
  myMissions: (t) => ['tenant', t, 'my-missions'],
  incidents: (t) => ['tenant', t, 'incidents'],
  overview: (t) => ['tenant', t, 'overview'],
  carrierBookings: (t) => ['tenant', t, 'bookings'],
}
