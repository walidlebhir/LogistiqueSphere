import { useQuery } from '@tanstack/react-query'
import { employeesApi } from '@/api/endpoints'
import { keys } from '@/api/queryClient'
import { useApiMutation } from '@/lib/useApiMutation'
import i18n from '@/i18n'

/** Équipe du tenant (TenantService) : réservé à l'ADMIN. */
export const useEmployees = (tenantId, options = {}) =>
  useQuery({ queryKey: keys.employees(tenantId), queryFn: () => employeesApi.list(tenantId), ...options })

const inv = (t) => [keys.employees(t), keys.usage(t)]

export const useInviteEmployee = (tenantId, onSuccess) =>
  useApiMutation({
    mutationFn: (body) => employeesApi.invite(tenantId, body),
    invalidate: inv(tenantId),
    successMessage: (e) => i18n.t('team.invited', { email: e.email }),
    onSuccess,
    silentErrors: true,
  })

export const useChangeRole = (tenantId, onSuccess) =>
  useApiMutation({
    mutationFn: ({ employee, role, agencyId }) => employeesApi.changeRole(tenantId, employee.id, { role, agencyId: agencyId || null }),
    invalidate: inv(tenantId),
    successMessage: (e) => i18n.t('team.roleChanged', { name: e.fullName }),
    onSuccess,
    silentErrors: true,
  })

export const useToggleEmployee = (tenantId) =>
  useApiMutation({
    mutationFn: (employee) =>
      employee.status === 'DISABLED' ? employeesApi.reactivate(tenantId, employee.id) : employeesApi.disable(tenantId, employee.id),
    invalidate: inv(tenantId),
    successMessage: (e) => i18n.t(e.status === 'DISABLED' ? 'team.disabled' : 'team.reactivated', { name: e.fullName }),
    silentErrors: true,
  })
