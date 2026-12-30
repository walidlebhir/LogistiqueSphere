import { useQuery } from '@tanstack/react-query'
import { dispatchApi } from '@/api/endpoints'
import { all, keys } from '@/api/queryClient'
import { useApiMutation } from '@/lib/useApiMutation'
import i18n from '@/i18n'

export const MISSION_TYPES = ['PICKUP', 'TRANSFER', 'DELIVERY', 'RETURN']

/** Hooks des missions (spec 06 dispatcher). Lecture : DISPATCHER, FLEET_MANAGER ; écriture : DISPATCHER (+ ADMIN). */
export const useMissions = (tenantId, params, options = {}) =>
  useQuery({ queryKey: keys.missions(tenantId, params), queryFn: () => dispatchApi.missions(tenantId, params), ...options })

export const useMission = (tenantId, id) =>
  useQuery({ queryKey: keys.mission(tenantId, id), queryFn: () => dispatchApi.mission(tenantId, id), enabled: !!id })

const invalidate = (t) => [all.missions(t), all.overview(t), all.drivers(t), all.pickupPlanning(t)]

export const useCreateMission = (tenantId, onSuccess) =>
  useApiMutation({
    mutationFn: (body) => dispatchApi.create(tenantId, body),
    invalidate: invalidate(tenantId),
    successMessage: () => i18n.t('missions.created'),
    onSuccess,
    silentErrors: true,
  })

export const useRescheduleMission = (tenantId, onSuccess) =>
  useApiMutation({
    mutationFn: ({ mission, ...body }) => dispatchApi.reschedule(tenantId, mission.id, { ...body, version: mission.version }),
    invalidate: invalidate(tenantId),
    successMessage: () => i18n.t('missions.rescheduled'),
    onSuccess,
    silentErrors: true,
  })

/** Affectation (US-DSP-04) : contrôles bloquants côté serveur (422 / 409 ASSIGNMENT_CONFLICT). */
export const useAssignMission = (tenantId, onSuccess) =>
  useApiMutation({
    mutationFn: ({ mission, driver, vehicleId, directAcceptance }) =>
      dispatchApi.assign(tenantId, mission.id, { driverId: driver.id, vehicleId: vehicleId || null, directAcceptance, version: mission.version }),
    invalidate: invalidate(tenantId),
    successMessage: (m, { driver }) => i18n.t('dispatch.assigned', { name: driver.fullName, label: m.label ?? '' }),
    onSuccess,
    silentErrors: true,
  })

export const useCancelMission = (tenantId, onSuccess) =>
  useApiMutation({
    mutationFn: ({ mission, reason }) => dispatchApi.cancel(tenantId, mission.id, reason),
    invalidate: invalidate(tenantId),
    successMessage: () => i18n.t('missions.cancelled'),
    onSuccess,
    silentErrors: true,
  })
