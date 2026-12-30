import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { PageHeader } from '@/components/ui/PageHeader'
import { Card } from '@/components/ui/Card'
import { Table } from '@/components/ui/Table'
import { Pager } from '@/components/ui/Pager'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { auditApi } from '@/api/endpoints'
import { keys } from '@/api/queryClient'
import { formatDate } from '@/lib/format'
import { useTenant } from '@/lib/useTenant'
import { useEmployees } from '@/features/team/api'

const ACTIONS = [
  'EMPLOYEE_INVITED', 'EMPLOYEE_ROLE_CHANGED', 'EMPLOYEE_DISABLED', 'EMPLOYEE_REACTIVATED',
  'VEHICLE_REGISTERED', 'VEHICLE_UPDATED', 'VEHICLE_OUT_OF_SERVICE', 'VEHICLE_ARCHIVED',
  'DRIVER_CREATED', 'DRIVER_UPDATED', 'DRIVER_ASSIGNED', 'INCIDENT_REPORTED', 'INCIDENT_RESOLVED',
  'CARRIER_PROFILE_UPDATED', 'TENANT_SETTINGS_UPDATED', 'SHIPMENT_AGENCY_ASSIGNED',
]

/** Journal d'audit du tenant (GET /audit-events, paginé, filtre par action). ADMIN uniquement. */
export default function AuditPage() {
  const { t } = useTranslation()
  const { tenantId } = useTenant()
  const [action, setAction] = useState('')
  const [page, setPage] = useState(0)
  const params = { action: action || undefined, page, size: 25 }
  const events = useQuery({ queryKey: keys.audit(tenantId, params), queryFn: () => auditApi.list(tenantId, params) })
  const employees = useEmployees(tenantId)
  const actorName = Object.fromEntries((employees.data ?? []).filter((e) => e.userId).map((e) => [e.userId, e.fullName]))

  return (
    <>
      <PageHeader title={t('audit.title')} subtitle={t('audit.subtitle')} />
      <Card>
        <div className="mb-4">
          <select className="input w-auto" value={action} onChange={(e) => { setAction(e.target.value); setPage(0) }} aria-label={t('audit.action')}>
            <option value="">{t('audit.allActions')}</option>
            {ACTIONS.map((a) => <option key={a} value={a}>{t(`audit.actions.${a}`, { defaultValue: a })}</option>)}
          </select>
        </div>
        {events.isPending ? <TableSkeleton /> : events.isError ? <ErrorState error={events.error} onRetry={events.refetch} /> : events.data.content.length === 0 ? (
          <EmptyState message={t('audit.empty')} />
        ) : (
          <>
            <Table columns={[{ label: t('audit.date') }, { label: t('audit.actor') }, { label: t('audit.action') }, { label: t('audit.details') }]}>
              {events.data.content.map((e) => (
                <tr key={e.id}>
                  <td className="whitespace-nowrap text-slate-600">{formatDate(e.occurredAt, { dateStyle: 'short', timeStyle: 'short' })}</td>
                  <td>{actorName[e.actorUserId] ?? <span className="ref text-xs">{e.actorUserId?.slice(0, 8) ?? '—'}</span>}</td>
                  <td className="font-medium">{t(`audit.actions.${e.action}`, { defaultValue: e.action })}</td>
                  <td className="max-w-80 truncate text-slate-600"><span className="text-xs text-slate-400">{e.entityType}</span> {e.details}</td>
                </tr>
              ))}
            </Table>
            <Pager page={events.data.page ?? page} totalPages={events.data.totalPages} total={events.data.totalElements} onChange={setPage} />
          </>
        )}
      </Card>
    </>
  )
}
