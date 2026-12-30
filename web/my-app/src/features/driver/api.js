import { useQuery } from '@tanstack/react-query'
import { driversApi, myMissionsApi } from '@/api/endpoints'
import { all, keys } from '@/api/queryClient'
import { useApiMutation } from '@/lib/useApiMutation'
import i18n from '@/i18n'

/** Motifs d'échec normalisés (FailMissionRequest.reason). */
export const PICKUP_FAIL_REASONS = ['ABSENT', 'MISSING_PARCEL', 'WRONG_ADDRESS', 'REFUSED', 'ACCESS_DENIED', 'DAMAGED', 'OTHER']
export const FAIL_REASONS = ['ABSENT', 'WRONG_ADDRESS', 'REFUSED', 'ACCESS_DENIED', 'COD_UNAVAILABLE', 'DAMAGED', 'OTHER']

/**
 * Espace du chauffeur connecté (spec 08) : rôle DRIVER exact (même un ADMIN n'y a pas accès,
 * car le backend exige une fiche chauffeur liée au compte).
 */
export const useMyDriver = (tenantId) => useQuery({ queryKey: keys.driverMe(tenantId), queryFn: () => driversApi.me(tenantId) })

export const useMyMissions = (tenantId, params) =>
  useQuery({ queryKey: keys.myMissions(tenantId, params), queryFn: () => myMissionsApi.list(tenantId, params), refetchInterval: 60_000 })

export const useMissionNotifications = (tenantId) =>
  useQuery({ queryKey: keys.myMissionNotifications(tenantId), queryFn: () => myMissionsApi.notifications(tenantId), refetchInterval: 30_000 })

export const usePickupContact = (tenantId, missionId) =>
  useQuery({ queryKey: ['tenant', tenantId, 'pickup-contact', missionId], queryFn: () => myMissionsApi.pickupContact(tenantId, missionId),
    staleTime: 0, gcTime: 0, retry: false })

const invalidate = (t) => [keys.driverMe(t), all.myMissions(t)]

export const useShift = (tenantId) =>
  useApiMutation({
    mutationFn: ({ action, vehicleId }) => (action === 'start' ? driversApi.startShift(tenantId, vehicleId || null) : driversApi.endShift(tenantId)),
    invalidate: invalidate(tenantId),
    successMessage: (_, { action }) => i18n.t(action === 'start' ? 'myDay.shiftStarted' : 'myDay.shiftEnded'),
  })

/** action : accept | decline (motif) | start | complete | fail (motif normalisé). */
export const useMissionAction = (tenantId, onSuccess) =>
  useApiMutation({
    mutationFn: ({ mission, action, reason }) => {
      const fn = myMissionsApi[action]
      const linked = mission.type === 'PICKUP' && mission.parcelCount > 0 && !!mission.transportLegId
      if (action === 'fail') return fn(tenantId, mission.id, reason, linked ? `pickup-failure-${mission.id}` : undefined)
      return action === 'decline' ? fn(tenantId, mission.id, reason) : fn(tenantId, mission.id)
    },
    invalidate: [...invalidate(tenantId), all.missions(tenantId), all.pickupPlanning(tenantId), all.overview(tenantId), ['tenant', tenantId, 'dispatch-notifications']],
    successMessage: (_, { action }) => i18n.t(`myDay.done.${action}`),
    onSuccess,
  })
