import { useMemo, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Plus } from 'lucide-react'
import { PageHeader } from '@/components/ui/PageHeader'
import { Button } from '@/components/ui/Button'
import { Card } from '@/components/ui/Card'
import { FilterTabs } from '@/components/ui/Toolbar'
import { Pager } from '@/components/ui/Pager'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { useTenant } from '@/lib/useTenant'
import { useToday } from '@/lib/useToday'
import { useVehicles } from '@/features/fleet/api'
import { useMissions } from '@/features/missions/api'
import { INCIDENT_TYPES, useIncidents } from './api'
import { IncidentList } from './IncidentList'
import { ReportIncidentModal } from './ReportIncidentModal'

const STATUSES = ['OPEN', 'ESCALATED', 'RESOLVED']

/**
 * Incidents d'exploitation (spec 06/09) : suivi, signalement, escalade et résolution.
 * Les listes de véhicules et de missions ne sont chargées que si le rôle a le droit de les lire.
 */
export default function IncidentsPage() {
  const { t } = useTranslation()
  const { tenantId, can } = useTenant()
  const [status, setStatus] = useState('OPEN')
  const [type, setType] = useState('')
  const [page, setPage] = useState(0)
  const [reporting, setReporting] = useState(false)
  const incidents = useIncidents(tenantId, { status: status || undefined, type: type || undefined, page })
  const vehicles = useVehicles(tenantId, {}, { enabled: can('fleet.read') })
  const today = useToday()
  const missions = useMissions(tenantId, { from: today, to: today, size: 100 }, { enabled: can('missions.read') })

  const plates = useMemo(() => Object.fromEntries((vehicles.data?.content ?? []).map((v) => [v.id, v.plateNumber])), [vehicles.data])
  const missionLabels = useMemo(() => Object.fromEntries((missions.data?.content ?? []).map((m) => [m.id, m.label])), [missions.data])

  return (
    <>
      <PageHeader
        title={t('incidents.title')}
        subtitle={t('incidents.subtitle')}
        actions={can('incidents.report') && <Button variant="danger" onClick={() => setReporting(true)}><Plus className="size-4" aria-hidden />{t('incidents.report')}</Button>}
      />
      <Card>
        <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
          <FilterTabs
            value={status}
            onChange={(v) => { setStatus(v); setPage(0) }}
            options={[{ value: '', label: t('common.all') }, ...STATUSES.map((s) => ({ value: s, label: t(`status.incidentStatus.${s}`) }))]}
          />
          <select className="input w-auto" value={type} onChange={(e) => { setType(e.target.value); setPage(0) }} aria-label={t('incidents.type')}>
            <option value="">{t('incidents.allTypes')}</option>
            {INCIDENT_TYPES.map((ty) => <option key={ty} value={ty}>{t(`status.incident.${ty}`)}</option>)}
          </select>
        </div>
        {incidents.isPending ? (
          <TableSkeleton />
        ) : incidents.isError ? (
          <ErrorState error={incidents.error} onRetry={incidents.refetch} />
        ) : incidents.data.content.length === 0 ? (
          <EmptyState message={t('incidents.empty')} />
        ) : (
          <>
            <IncidentList incidents={incidents.data.content} plates={plates} missionLabels={missionLabels} />
            <Pager page={incidents.data.page ?? page} totalPages={incidents.data.totalPages} total={incidents.data.totalElements} onChange={setPage} />
          </>
        )}
      </Card>
      {can('incidents.report') && (
        <ReportIncidentModal
          open={reporting}
          onClose={() => setReporting(false)}
          tenantId={tenantId}
          vehicles={vehicles.data?.content ?? []}
          missions={missions.data?.content ?? []}
        />
      )}
    </>
  )
}
