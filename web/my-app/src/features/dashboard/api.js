import { useQuery } from '@tanstack/react-query'
import { dispatchApi, subscriptionApi } from '@/api/endpoints'
import { keys } from '@/api/queryClient'

/** Tableau de bord des opérations du jour (GET /operations/overview). Rôles : ADMIN, DISPATCHER, FLEET_MANAGER. */
export const useOverview = (tenantId, { enabled = true, date } = {}) =>
  useQuery({ queryKey: keys.overview(tenantId, date), queryFn: () => dispatchApi.overview(tenantId, date), enabled, refetchInterval: 60_000 })

/** Quotas et consommation (GET /subscription/usage). Rôles : ADMIN, ACCOUNTANT. */
export const useUsage = (tenantId, { enabled = true } = {}) =>
  useQuery({ queryKey: keys.usage(tenantId), queryFn: () => subscriptionApi.usage(tenantId), enabled })
