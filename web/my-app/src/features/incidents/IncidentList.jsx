import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { ArrowUpCircle, CheckCircle2, TriangleAlert } from 'lucide-react'
import { Button } from '@/components/ui/Button'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { ReasonModal } from '@/components/ui/ReasonModal'
import { formatDate } from '@/lib/format'
import { useTenant } from '@/lib/useTenant'
import { canResolve, useEscalateIncident, useResolveIncident } from './api'

/**
 * Liste d'incidents avec les actions permises au rôle courant (escalader, résoudre avec une note).
 * `plates` / `missionLabels` : dictionnaires id → libellé pour afficher les rattachements.
 */
export function IncidentList({ incidents, plates = {}, missionLabels = {}, compact = false }) {
  const { t } = useTranslation()
  const { tenantId, role, can } = useTenant()
  const escalate = useEscalateIncident(tenantId)
  const [resolving, setResolving] = useState(null)
  const resolve = useResolveIncident(tenantId, () => setResolving(null))

  return (
    <>
      <ul className="divide-y divide-line">
        {incidents.map((i) => (
          <li key={i.id} className="flex flex-wrap items-start gap-3 py-3.5">
            <span className="grid size-9 shrink-0 place-items-center rounded-lg bg-red-50 text-red-600"><TriangleAlert className="size-4" aria-hidden /></span>
            <div className="min-w-0 flex-1 basis-56">
              <div className="flex flex-wrap items-center gap-2">
                <StatusBadge domain="incident" value={i.type} />
                <StatusBadge domain="incidentStatus" value={i.status} />
                <span className="text-xs text-slate-500">{formatDate(i.createdAt, { dateStyle: 'short', timeStyle: 'short' })}</span>
              </div>
              <p className="mt-1 text-[13.5px]">{i.description}</p>
              {!compact && (i.vehicleId || i.missionId) && (
                <p className="mt-1 text-xs text-slate-500">
                  {i.vehicleId && <span className="ref me-2">{plates[i.vehicleId] ?? t('incidents.vehicle')}</span>}
                  {i.missionId && <span>{missionLabels[i.missionId] ?? t('incidents.mission')}</span>}
                </p>
              )}
              {i.resolutionNote && <p className="mt-1 rounded-lg bg-green-50 px-2.5 py-1.5 text-xs text-green-800">{i.resolutionNote}</p>}
            </div>
            <div className="ms-auto flex gap-1.5">
              {i.status === 'OPEN' && can('incidents.escalate') && (
                <Button size="sm" variant="outline" loading={escalate.isPending && escalate.variables?.id === i.id} onClick={() => escalate.mutate(i)}>
                  <ArrowUpCircle className="size-3.5" aria-hidden />{t('incidents.escalate')}
                </Button>
              )}
              {canResolve(role, can, i) && (
                <Button size="sm" variant="dark" onClick={() => setResolving(i)}>
                  <CheckCircle2 className="size-3.5" aria-hidden />{t('incidents.resolve')}
                </Button>
              )}
            </div>
          </li>
        ))}
      </ul>
      <ReasonModal
        open={!!resolving}
        title={t('incidents.resolveTitle')}
        label={t('incidents.resolutionNote')}
        confirmLabel={t('incidents.resolve')}
        tone="primary"
        loading={resolve.isPending}
        error={resolve.error}
        onClose={() => setResolving(null)}
        onConfirm={(note) => resolving && resolve.mutate({ incident: resolving, note })}
      />
    </>
  )
}
