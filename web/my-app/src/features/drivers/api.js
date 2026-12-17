import { useQuery } from '@tanstack/react-query'
import { driversApi } from '@/api/endpoints'
import { all, keys } from '@/api/queryClient'
import { useApiMutation } from '@/lib/useApiMutation'
import i18n from '@/i18n'

/** Catégories de permis acceptées par le backend (INVALID_LICENSE_CATEGORY sinon). */
export const LICENSE_CATEGORIES = ['A', 'B', 'C', 'CE', 'D']
export const SKILLS = ['FRAGILE', 'REFRIGERATED', 'ADR', 'HEAVY']

/** Chauffeurs (DriverService). Lecture : FLEET_MANAGER, DISPATCHER ; écriture : FLEET_MANAGER (+ ADMIN). */
export const useDrivers = (tenantId, params = {}, options = {}) =>
  useQuery({ queryKey: keys.drivers(tenantId, params), queryFn: () => driversApi.list(tenantId, params), ...options })

export const useLicenseAlerts = (tenantId, options = {}) =>
  useQuery({ queryKey: keys.licenseAlerts(tenantId), queryFn: () => driversApi.licenseAlerts(tenantId, 30), ...options })

const invalidate = (t) => [all.drivers(t), all.overview(t)]

/** Création d'un dossier (à partir d'un employé DRIVER) ou modification (avec version). */
export const useSaveDriver = (tenantId, onSuccess) =>
  useApiMutation({
    mutationFn: ({ driver, body }) =>
      driver ? driversApi.update(tenantId, driver.id, { ...body, version: driver.version }) : driversApi.create(tenantId, body),
    invalidate: invalidate(tenantId),
    successMessage: (d, { driver }) => i18n.t(driver ? 'drivers.updated' : 'drivers.created', { name: d.fullName }),
    onSuccess,
    silentErrors: true,
  })

/** Véhicule habituel (PUT /drivers/{id}/vehicle) : uniquement hors service. */
export const useAssignUsualVehicle = (tenantId, onSuccess) =>
  useApiMutation({
    mutationFn: ({ driver, vehicleId }) => driversApi.assignVehicle(tenantId, driver.id, vehicleId || null),
    invalidate: [...invalidate(tenantId), all.vehicles(tenantId)],
    successMessage: (d) => i18n.t('drivers.vehicleSaved', { name: d.fullName }),
    onSuccess,
    silentErrors: true,
  })
