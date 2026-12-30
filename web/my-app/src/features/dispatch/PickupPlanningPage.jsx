import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { PageHeader } from '@/components/ui/PageHeader'
import { Card } from '@/components/ui/Card'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Field } from '@/components/ui/Field'
import { Modal } from '@/components/ui/Modal'
import { useSites } from '@/features/sites/api'
import { Table } from '@/components/ui/Table'
import { Pager } from '@/components/ui/Pager'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { useTenant } from '@/lib/useTenant'
import { useAuthStore } from '@/stores/authStore'
import { formatDate, formatNumber } from '@/lib/format'
import { errorMessage } from '@/lib/errorMessage'
import { useAssignPickupAgency, usePickupPlanning, usePickupPlanningTenant, usePlanPickup } from './api'

const INITIAL_FILTERS = { from: '', to: '', agency: '', zone: '', offer: '', status: '' }

/** US-DSP-01 : expéditions confirmées à collecter, distinctes des missions. */
export default function PickupPlanningPage() {
  const { tenantId, membership, role } = useTenant()
  const userId = useAuthStore((state) => state.user?.id)
  const scope = role === 'DISPATCHER' ? membership?.agencyId : null
  return <PickupPlanningList key={`${tenantId}:${userId}:${role}:${scope ?? ''}`} tenantId={tenantId} scope={scope} role={role} userId={userId} />
}

function PickupPlanningList({ tenantId, scope, role, userId }) {
  const { t } = useTranslation()
  const [page, setPage] = useState(0)
  const [draft, setDraft] = useState(INITIAL_FILTERS)
  const [filters, setFilters] = useState(INITIAL_FILTERS)
  const [dateError, setDateError] = useState(false)
  const [assignment, setAssignment] = useState(null)
  const [agencyChoice, setAgencyChoice] = useState('')
  const [planning, setPlanning] = useState(null)
  const [schedule, setSchedule] = useState({ date: '', start: '', end: '' })
  const update = (field, value) => {
    setDraft((current) => ({ ...current, [field]: value }))
    setDateError(false)
  }
  const params = {
    page, size: 20,
    ...(filters.from && { from: filters.from }),
    ...(filters.to && { to: filters.to }),
    ...(!scope && filters.agency === 'unassigned' && { unassigned: true }),
    ...(!scope && filters.agency && filters.agency !== 'unassigned' && { agencyId: filters.agency }),
    ...(filters.offer.trim() && { offer: filters.offer.trim() }),
    ...(filters.zone.trim() && { zone: filters.zone.trim() }),
    ...(filters.status && { status: filters.status }),
  }
  const queue = usePickupPlanning(tenantId, params, { role, scope, userId })
  const sites = useSites(tenantId, { enabled: !scope })
  const agencies = scope ? [] : (sites.data?.filter((site) => site.kind === 'AGENCY') ?? [])
  const activeAgencies = agencies.filter((agency) => agency.status === 'ACTIVE')
  const assign = useAssignPickupAgency(tenantId, () => setAssignment(null))
  const plan = usePlanPickup(tenantId, () => setPlanning(null))
  const validWindow = (!schedule.start && !schedule.end) ||
    (!!schedule.start && !!schedule.end && schedule.end > schedule.start)
  const submitPlan = () => {
    if (!planning || plan.isPending || !schedule.date || !validWindow) return
    plan.mutate({
      shipmentId: planning.shipmentId, version: planning.version, scheduledDate: schedule.date,
      windowStart: schedule.start ? `${schedule.start}:00Z` : null,
      windowEnd: schedule.end ? `${schedule.end}:00Z` : null,
    }, { onError: (error) => {
      if ([404, 409].includes(error.status)) {
        setPlanning(null)
        queue.refetch()
      }
    } })
  }
  const beginAssignment = (shipment) => {
    setAgencyChoice('')
    assign.reset()
    setAssignment(shipment)
    sites.refetch()
  }
  const confirmAgency = () => {
    if (!assignment || assign.isPending || !activeAgencies.some((agency) => agency.id === agencyChoice)) return
    assign.mutate({ shipmentId: assignment.shipmentId, agencyId: agencyChoice, version: assignment.version }, {
      onError: (error) => {
        if (error.status === 409) {
          setAssignment(null)
          queue.refetch()
        } else if (error.status === 404) {
          sites.refetch()
          queue.refetch()
          setAssignment(null)
        }
      },
    })
  }
  const apply = (event) => {
    event.preventDefault()
    if (draft.from && draft.to && draft.from > draft.to) {
      setDateError(true)
      return
    }
    setFilters({ ...draft })
    setPage(0)
  }
  const reset = () => {
    setDraft(INITIAL_FILTERS)
    setFilters(INITIAL_FILTERS)
    setDateError(false)
    setPage(0)
  }
  const tenant = usePickupPlanningTenant(tenantId)
  const date = (value) => formatDate(value, { dateStyle: 'short', timeStyle: 'short' }, tenant.data?.timezone)

  return (
    <>
      <PageHeader title={t('pickupPlanning.title')} subtitle={t('pickupPlanning.subtitle')}
        actions={<Link className="text-sm font-semibold text-brand" to={`/t/${tenantId}/missions`}>{t('nav.missions')}</Link>} />
      <Card>
        <form onSubmit={apply} className="space-y-3">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
            <Field label={t('pickupPlanning.from')}><input className="input" type="date" value={draft.from}
              onChange={(e) => update('from', e.target.value)} /></Field>
            <Field label={t('pickupPlanning.to')} error={dateError ? t('pickupPlanning.invalidDates') : undefined}>
              <input className="input" type="date" value={draft.to} onChange={(e) => update('to', e.target.value)} />
            </Field>
            {!scope && <Field label={t('pickupPlanning.agency')}>
              <select className="input" value={draft.agency} onChange={(e) => update('agency', e.target.value)}>
                <option value="">{t('common.all')}</option>
                <option value="unassigned">{t('pickupPlanning.unassigned')}</option>
                {agencies.map((agency) => <option key={agency.id} value={agency.id}>{agency.name}</option>)}
              </select>
            </Field>}
            <Field label={t('pickupPlanning.zone')}>
              <input className="input" value={draft.zone} maxLength={200} onChange={(e) => update('zone', e.target.value)} />
            </Field>
            <Field label={t('pickupPlanning.offer')}>
              <input className="input" value={draft.offer} maxLength={200} onChange={(e) => update('offer', e.target.value)} />
            </Field>
            <Field label={t('common.status')}>
              <select className="input" value={draft.status} onChange={(e) => update('status', e.target.value)}>
                <option value="">{t('common.all')}</option>
                <option value="CREATED">{t('status.shipment.CREATED')}</option>
                <option value="READY_FOR_PICKUP">{t('status.shipment.READY_FOR_PICKUP')}</option>
              </select>
            </Field>
          </div>
          {!scope && sites.isError && <ErrorState error={sites.error} onRetry={sites.refetch} />}
          {scope && <p className="text-sm text-slate-600">{t('pickupPlanning.scoped')}</p>}
          <div className="flex flex-wrap gap-2">
            <Button type="submit">{t('pickupPlanning.apply')}</Button>
            <Button variant="outline" onClick={reset}>{t('pickupPlanning.reset')}</Button>
          </div>
        </form>
      </Card>
      <Card>
        {queue.isPending ? <TableSkeleton /> : queue.isError ? (
          <ErrorState error={queue.error} onRetry={queue.refetch} />
        ) : (
          <>
            {queue.data.content.length === 0 ? <EmptyState message={t('pickupPlanning.empty')} /> : (
              <Table minWidth={900} columns={[
                { label: t('pickupPlanning.tracking') }, { label: t('pickupPlanning.route') },
                { label: t('pickupPlanning.parcel') }, { label: t('pickupPlanning.slot') },
                { label: t('pickupPlanning.agency') }, { label: t('common.status') },
              ]}>
                {queue.data.content.map((shipment) => (
                  <tr key={shipment.shipmentId}>
                    <td>
                      <Link className="font-mono font-semibold text-brand hover:underline" dir="ltr" to={`/t/${tenantId}/tracking/${shipment.shipmentId}`}>{shipment.trackingNumber}</Link>
                      <p className="text-xs text-slate-500"><bdi>{shipment.offerName}</bdi></p>
                      {shipment.serviceType === 'EXPRESS' && <Badge tone="orange">{t('pickupPlanning.express')}</Badge>}
                    </td>
                    <td>
                      <p>{t('pickupPlanning.origin')}: <bdi>{shipment.originCity}</bdi></p>
                      <p>{t('pickupPlanning.destination')}: <bdi>{shipment.destinationCity}</bdi></p>
                    </td>
                    <td>
                      <p className="font-mono text-xs" dir="ltr">{shipment.barcode}</p>
                      <p>{formatNumber(shipment.weightKg, { style: 'unit', unit: 'kilogram' })}</p>
                    </td>
                    <td className="text-slate-600">
                      {shipment.pickupSlotStart ? <><p>{date(shipment.pickupSlotStart)}</p><p>{date(shipment.pickupSlotEnd)}</p></> : <><p>{t('pickupPlanning.noSlot')}</p><p className="text-xs">{t('pickupPlanning.createdOn')}: {date(shipment.createdAt)}</p></>}
                    </td>
                    <td>
                      {shipment.agencyId ? (agencies.find((agency) => agency.id === shipment.agencyId)?.name ?? t('pickupPlanning.assigned')) : (
                        <div className="flex flex-col items-start gap-2">
                          <span>{t('pickupPlanning.unassigned')}</span>
                          {!scope && ['ADMIN', 'DISPATCHER'].includes(role) && <Button size="sm" variant="outline"
                            onClick={() => beginAssignment(shipment)}>{t('pickupPlanning.assignAgency')}</Button>}
                        </div>
                      )}
                    </td>
                    <td>
                      <div className="flex flex-col items-start gap-2">
                        <StatusBadge domain="shipment" value={shipment.status} />
                        {shipment.agencyId && ['ADMIN', 'DISPATCHER'].includes(role) && (
                          <Button size="sm" onClick={() => {
                            setSchedule({ date: '', start: '', end: '' })
                            plan.reset()
                            setPlanning(shipment)
                          }}>{t('pickupPlanning.plan')}</Button>
                        )}
                      </div>
                    </td>
                  </tr>
                ))}
              </Table>
            )}
            <Pager page={queue.data.page} totalPages={queue.data.totalPages} total={queue.data.totalElements} onChange={setPage} />
            {page > 0 && queue.data.content.length === 0 && (
              <button type="button" className="text-sm font-semibold text-brand" onClick={() => setPage(0)}>{t('common.previous')}</button>
            )}
          </>
        )}
      </Card>
      <Modal open={!!assignment} title={t('pickupPlanning.assignAgency')} subtitle={assignment?.trackingNumber}
        variant="dialog" onClose={() => !assign.isPending && setAssignment(null)}
        footer={<>
          <Button variant="outline" disabled={assign.isPending} onClick={() => setAssignment(null)}>{t('common.cancel')}</Button>
          <Button loading={assign.isPending} disabled={sites.isFetching || sites.isError || !activeAgencies.some((agency) => agency.id === agencyChoice)}
            onClick={confirmAgency}>{t('pickupPlanning.assignAgency')}</Button>
        </>}>
        {sites.isFetching ? <TableSkeleton rows={1} /> : sites.isError ? <ErrorState error={sites.error} onRetry={sites.refetch} /> : activeAgencies.length === 0 ? (
          <EmptyState message={t('pickupPlanning.noActiveAgencies')} />
        ) : (
          <Field label={t('pickupPlanning.agency')}>
            <select className="input" value={agencyChoice} disabled={assign.isPending} onChange={(e) => setAgencyChoice(e.target.value)}>
              <option value="">{t('pickupPlanning.chooseAgency')}</option>
              {activeAgencies.map((agency) => <option key={agency.id} value={agency.id}>{agency.name}</option>)}
            </select>
          </Field>
        )}
      </Modal>
      <Modal open={!!planning} title={t('pickupPlanning.plan')} subtitle={planning?.trackingNumber}
        variant="dialog" onClose={() => !plan.isPending && setPlanning(null)}
        footer={<>
          <Button variant="outline" disabled={plan.isPending} onClick={() => setPlanning(null)}>{t('common.cancel')}</Button>
          <Button loading={plan.isPending} disabled={!schedule.date || !validWindow} onClick={submitPlan}>{t('pickupPlanning.plan')}</Button>
        </>}>
        <div className="space-y-3">
          <Field label={t('pickupPlanning.scheduledDate')}>
            <input type="date" className="input" value={schedule.date} disabled={plan.isPending}
              onChange={(e) => setSchedule((s) => ({ ...s, date: e.target.value }))} required />
          </Field>
          <Field label={t('pickupPlanning.windowStart')}>
            <input type="datetime-local" className="input" value={schedule.start} disabled={plan.isPending}
              onChange={(e) => setSchedule((s) => ({ ...s, start: e.target.value }))} />
          </Field>
          <Field label={t('pickupPlanning.windowEnd')} error={!validWindow ? t('pickupPlanning.invalidWindow') : undefined}>
            <input type="datetime-local" className="input" value={schedule.end} disabled={plan.isPending}
              onChange={(e) => setSchedule((s) => ({ ...s, end: e.target.value }))} />
          </Field>
          {plan.error?.status === 400 && (
            <p role="alert" className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{errorMessage(plan.error)}</p>
          )}
        </div>
      </Modal>
    </>
  )
}
