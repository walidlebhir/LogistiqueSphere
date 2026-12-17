import { useQuery } from '@tanstack/react-query'
import { vehiclesApi } from '@/api/endpoints'
import { all, keys } from '@/api/queryClient'
import { useApiMutation } from '@/lib/useApiMutation'
import i18n from '@/i18n'

/** Types et équipements de véhicule (CreateVehicleRequest). */
export const VEHICLE_TYPES = ['MOTORBIKE', 'VAN', 'TRUCK', 'SEMI_TRAILER']
export const EQUIPMENT = ['TAIL_LIFT', 'REFRIGERATED']

/**
 * Flotte (VehicleService). Lecture : FLEET_MANAGER, DISPATCHER ; écriture : FLEET_MANAGER (+ ADMIN).
 * La liste est paginée côté serveur ({content, totalElements…}).
 */
export const useVehicles = (tenantId, params = {}, options = {}) =>
  useQuery({ queryKey: keys.vehicles(tenantId, params), queryFn: () => vehiclesApi.list(tenantId, { size: 100, ...params }), ...options })

export const useDocumentAlerts = (tenantId, options = {}) =>
  useQuery({ queryKey: keys.documentAlerts(tenantId), queryFn: () => vehiclesApi.documentAlerts(tenantId, 30), ...options })

const invalidate = (t) => [all.vehicles(t), all.overview(t), all.drivers(t)]

/** Création (POST) ou modification (PUT avec version) d'un véhicule. */
export const useSaveVehicle = (tenantId, onSuccess) =>
  useApiMutation({
    mutationFn: ({ vehicle, body }) =>
      vehicle ? vehiclesApi.update(tenantId, vehicle.id, { ...body, version: vehicle.version }) : vehiclesApi.create(tenantId, body),
    invalidate: invalidate(tenantId),
    successMessage: (v, { vehicle }) => i18n.t(vehicle ? 'fleet.updated' : 'fleet.created', { plate: v.plateNumber }),
    onSuccess,
    silentErrors: true,
  })

/** Transitions de statut : maintenance | out-of-service (motif obligatoire) | return-to-service | archive. */
export const useVehicleTransition = (tenantId, onSuccess) =>
  useApiMutation({
    mutationFn: ({ vehicle, action, reason }) => vehiclesApi.transition(tenantId, vehicle.id, action, { reason: reason || null, version: vehicle.version }),
    invalidate: invalidate(tenantId),
    successMessage: (v, { action }) => i18n.t(`fleet.done.${action}`, { plate: v.plateNumber }),
    onSuccess,
  })
