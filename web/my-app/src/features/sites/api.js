import { useQuery } from '@tanstack/react-query'
import { carrierApi } from '@/api/endpoints'
import { keys } from '@/api/queryClient'
import { useApiMutation } from '@/lib/useApiMutation'
import i18n from '@/i18n'

/**
 * Agences et hubs du transporteur (CarrierService).
 * Lecture : tout membre ; ouverture / fermeture : ADMIN.
 */
export const useSites = (tenantId, options = {}) =>
  useQuery({ queryKey: keys.sites(tenantId), queryFn: () => carrierApi.sites(tenantId), staleTime: 5 * 60_000, ...options })

/** Dictionnaire id → nom, pratique pour afficher l'agence d'un véhicule ou d'une mission. */
export const siteNames = (sites = []) => Object.fromEntries(sites.map((s) => [s.id, s.name]))

export const useCreateSite = (tenantId, onSuccess) =>
  useApiMutation({
    mutationFn: ({ kind, ...body }) => (kind === 'HUB' ? carrierApi.createHub(tenantId, body) : carrierApi.createAgency(tenantId, body)),
    invalidate: [keys.sites(tenantId)],
    successMessage: (s) => i18n.t('sites.created', { name: s.name }),
    onSuccess,
    silentErrors: true,
  })

export const useCloseSite = (tenantId, onSuccess) =>
  useApiMutation({
    mutationFn: (site) => carrierApi.closeSite(tenantId, site),
    invalidate: [keys.sites(tenantId)],
    successMessage: (s) => i18n.t('sites.closed', { name: s.name }),
    onSuccess,
    silentErrors: true,
  })
