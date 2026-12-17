import { useQuery } from '@tanstack/react-query'
import { carrierApi } from '@/api/endpoints'
import { keys } from '@/api/queryClient'
import { useApiMutation } from '@/lib/useApiMutation'
import i18n from '@/i18n'

/**
 * Profil public du transporteur et zones de couverture (CarrierService).
 * Lecture : tout membre ; édition du profil : SALES (+ ADMIN) ; soumission / masquage et zones : ADMIN.
 */
export const useProfile = (tenantId) => useQuery({ queryKey: keys.profile(tenantId), queryFn: () => carrierApi.profile(tenantId) })
export const useZones = (tenantId) => useQuery({ queryKey: keys.zones(tenantId), queryFn: () => carrierApi.zones(tenantId) })

export const useUpdateProfile = (tenantId) =>
  useApiMutation({
    mutationFn: (body) => carrierApi.updateProfile(tenantId, body),
    invalidate: [keys.profile(tenantId)],
    successMessage: () => i18n.t('marketplace.saved'),
    silentErrors: true,
  })

/** action : submit (demande de publication) | hide (retrait de la marketplace). */
export const useProfileVisibility = (tenantId) =>
  useApiMutation({
    mutationFn: (action) => (action === 'hide' ? carrierApi.hideProfile(tenantId) : carrierApi.submitProfile(tenantId)),
    invalidate: [keys.profile(tenantId)],
    successMessage: (_, action) => i18n.t(action === 'hide' ? 'marketplace.hidden' : 'marketplace.submitted'),
  })

export const useCreateZone = (tenantId, onSuccess) =>
  useApiMutation({
    mutationFn: (body) => carrierApi.createZone(tenantId, body),
    invalidate: [keys.zones(tenantId)],
    successMessage: (z) => i18n.t('zones.created', { name: z.name }),
    onSuccess,
    silentErrors: true,
  })

export const useDeleteZone = (tenantId) =>
  useApiMutation({
    mutationFn: (zone) => carrierApi.deleteZone(tenantId, zone.id),
    invalidate: [keys.zones(tenantId)],
    successMessage: () => i18n.t('zones.deleted'),
  })
