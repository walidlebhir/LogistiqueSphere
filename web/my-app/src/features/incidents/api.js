import { useQuery } from '@tanstack/react-query'
import { incidentsApi } from '@/api/endpoints'
import { all, keys } from '@/api/queryClient'
import { useApiMutation } from '@/lib/useApiMutation'
import i18n from '@/i18n'

export const INCIDENT_TYPES = ['LOSS', 'DAMAGE', 'ABSENT', 'BREAKDOWN', 'REFUSAL', 'DELAY', 'ACCIDENT']
/** Types qu'un responsable flotte peut résoudre (les autres : dispatcher). */
export const VEHICLE_INCIDENTS = ['BREAKDOWN', 'ACCIDENT']

/**
 * Incidents (IncidentService). Lecture : tout membre (un chauffeur ne voit que les siens) ;
 * signalement : DISPATCHER, AGENT, FLEET_MANAGER, DRIVER ; escalade : DISPATCHER ;
 * résolution : DISPATCHER, FLEET_MANAGER (pannes et accidents seulement).
 */
export const useIncidents = (tenantId, params = {}, options = {}) =>
  useQuery({ queryKey: keys.incidents(tenantId, params), queryFn: () => incidentsApi.list(tenantId, { size: 50, ...params }), ...options })

const invalidate = (t) => [all.incidents(t), all.overview(t), all.vehicles(t)]

export const useReportIncident = (tenantId, onSuccess) =>
  useApiMutation({
    mutationFn: (body) => incidentsApi.report(tenantId, body),
    invalidate: invalidate(tenantId),
    successMessage: () => i18n.t('incidents.reported'),
    onSuccess,
    silentErrors: true,
  })

export const useEscalateIncident = (tenantId) =>
  useApiMutation({
    mutationFn: (incident) => incidentsApi.escalate(tenantId, incident.id),
    invalidate: invalidate(tenantId),
    successMessage: () => i18n.t('incidents.escalated'),
  })

export const useResolveIncident = (tenantId, onSuccess) =>
  useApiMutation({
    mutationFn: ({ incident, note }) => incidentsApi.resolve(tenantId, incident.id, note),
    invalidate: invalidate(tenantId),
    successMessage: () => i18n.t('incidents.resolved'),
    onSuccess,
    silentErrors: true,
  })

/** Peut-on résoudre cet incident avec ce rôle ? (même règle que le backend) */
export const canResolve = (role, can, incident) =>
  incident.status !== 'RESOLVED' && can('incidents.resolve') && (role !== 'FLEET_MANAGER' || VEHICLE_INCIDENTS.includes(incident.type))
