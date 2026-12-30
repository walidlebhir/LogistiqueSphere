import { useQuery } from '@tanstack/react-query'
import { dispatchApi, tenantApi } from '@/api/endpoints'
import { all, keys } from '@/api/queryClient'
import { useApiMutation } from '@/lib/useApiMutation'
import i18n from '@/i18n'

export const useDispatchNotifications = (tenantId, enabled) => useQuery({
  queryKey: ['tenant', tenantId, 'dispatch-notifications'], queryFn: () => dispatchApi.notifications(tenantId),
  refetchInterval: 30_000, enabled,
})

export const usePickupPlanning = (tenantId, params, access) =>
  useQuery({
    queryKey: [...keys.pickupPlanning(tenantId, params), access],
    queryFn: () => dispatchApi.pickupPlanning(tenantId, params),
    refetchInterval: 30_000,
  })

export const usePickupPlanningTenant = (tenantId) =>
  useQuery({ queryKey: keys.tenant(tenantId), queryFn: () => tenantApi.get(tenantId) })

export const useAssignPickupAgency = (tenantId, onSuccess) =>
  useApiMutation({
    mutationFn: ({ shipmentId, agencyId, version }) => dispatchApi.assignPickupAgency(tenantId, shipmentId, { agencyId, version }),
    invalidate: [all.pickupPlanning(tenantId), ['tenant', tenantId, 'audit']],
    successMessage: () => i18n.t('pickupPlanning.agencyAssigned'),
    onSuccess,
  })

export const usePlanPickup = (tenantId, onSuccess) =>
  useApiMutation({
    mutationFn: ({ shipmentId, ...body }) => dispatchApi.planPickup(tenantId, shipmentId, body),
    invalidate: [all.pickupPlanning(tenantId), all.missions(tenantId), all.overview(tenantId), ['tenant', tenantId, 'audit']],
    successMessage: () => i18n.t('pickupPlanning.planned'),
    onSuccess,
  })
