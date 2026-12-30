import { useMemo, useState } from 'react'
import { useSearchParams } from 'react-router'
import { useTranslation } from 'react-i18next'
import { CalendarClock, History, Plus, UserPlus, XCircle } from 'lucide-react'
import { PageHeader } from '@/components/ui/PageHeader'
import { Button } from '@/components/ui/Button'
import { Card } from '@/components/ui/Card'
import { Table } from '@/components/ui/Table'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { Modal } from '@/components/ui/Modal'
import { ReasonModal } from '@/components/ui/ReasonModal'
import { FilterTabs } from '@/components/ui/Toolbar'
import { Pager } from '@/components/ui/Pager'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { formatDate, formatTime } from '@/lib/format'
import { useTenant } from '@/lib/useTenant'
import { localIsoDate } from '@/lib/useToday'
import { useSites, siteNames } from '@/features/sites/api'
import { useDrivers } from '@/features/drivers/api'
import { useVehicles } from '@/features/fleet/api'
import { MISSION_TYPES, useCancelMission, useMissions } from './api'
import { MissionFormModal } from './MissionFormModal'
import { AssignModal } from './AssignModal'
import { DeliveryFailuresModal } from './DeliveryFailuresModal'
import { DirectDeliveryModal } from './DirectDeliveryModal'

const STATUSES = ['PLANNED', 'ASSIGNED', 'IN_PROGRESS', 'COMPLETED', 'FAILED', 'CANCELLED']

/**
 * Planification des missions (spec 06 dispatcher) : liste filtrée et paginée,
 * création, replanification, affectation, annulation et historique des affectations.
 * Écriture : DISPATCHER (+ ADMIN) ; le FLEET_MANAGER consulte seulement.
 */
export default function MissionsPage() {
  const { t } = useTranslation()
  const { tenantId, can } = useTenant()
  const writable = can('missions.write')
  const [searchParams, setSearchParams] = useSearchParams()
  const [from, setFrom] = useState(() => localIsoDate(0))
  const [to, setTo] = useState(() => localIsoDate(7))
  const [status, setStatus] = useState('')
  const [type, setType] = useState('')
  const [page, setPage] = useState(0)

  const params = { from, to, status: status || undefined, type: type || undefined, page, size: 20 }
  const missions = useMissions(tenantId, params)
  const sites = useSites(tenantId)
  const drivers = useDrivers(tenantId, {}, { enabled: writable })
  const vehicles = useVehicles(tenantId, {}, { enabled: writable })
  const names = useMemo(() => siteNames(sites.data), [sites.data])

  const [form, setForm] = useState(() => (searchParams.get('new') ? { mission: null } : null))
  const [assigning, setAssigning] = useState(null)
  const [failureQueue, setFailureQueue] = useState(false)
  const [planningDelivery, setPlanningDelivery] = useState(null)
  const [cancelling, setCancelling] = useState(null)
  const [details, setDetails] = useState(null)
  const cancel = useCancelMission(tenantId, () => setCancelling(null))

  const closeForm = () => {
    setForm(null)
    if (searchParams.get('new')) setSearchParams({}, { replace: true })
  }
  const filter = (fn) => (v) => {
    fn(v)
    setPage(0)
  }
  const modifiable = (m) => ['PLANNED', 'ASSIGNED'].includes(m.status)

  return (
    <>
      <PageHeader
        title={t('missions.title')}
        subtitle={t('missions.subtitle')}
        actions={writable && <><Button variant="outline" onClick={() => setFailureQueue(true)}>{t('deliveryFailure.queue')}</Button><Button onClick={() => setForm({ mission: null })}><Plus className="size-4" aria-hidden />{t('missions.create')}</Button></>}
      />

      <Card>
        <div className="mb-4 flex flex-wrap items-end gap-3">
          <label className="text-[13px]">
            <span className="label">{t('missions.from')}</span>
            <input type="date" className="input" value={from} onChange={(e) => filter(setFrom)(e.target.value)} />
          </label>
          <label className="text-[13px]">
            <span className="label">{t('missions.to')}</span>
            <input type="date" className="input" value={to} min={from} onChange={(e) => filter(setTo)(e.target.value)} />
          </label>
          <label className="text-[13px]">
            <span className="label">{t('missions.type')}</span>
            <select className="input" value={type} onChange={(e) => filter(setType)(e.target.value)}>
              <option value="">{t('common.all')}</option>
              {MISSION_TYPES.map((ty) => <option key={ty} value={ty}>{t(`status.mission.${ty}`)}</option>)}
            </select>
          </label>
        </div>
        <FilterTabs
          className="mb-4"
          value={status}
          onChange={filter(setStatus)}
          options={[{ value: '', label: t('common.all') }, ...STATUSES.map((s) => ({ value: s, label: t(`status.missionStatus.${s}`) }))]}
        />

        {missions.isPending ? (
          <TableSkeleton />
        ) : missions.isError ? (
          <ErrorState error={missions.error} onRetry={missions.refetch} />
        ) : missions.data.content.length === 0 ? (
          <EmptyState message={t('missions.empty')} />
        ) : (
          <>
            <Table
              minWidth={900}
              columns={[
                { label: t('missions.mission') },
                { label: t('missions.scheduledDate') },
                { label: t('missions.agency') },
                { label: t('dispatch.driver') },
                { label: t('common.status') },
                { label: t('common.actions'), end: true },
              ]}
            >
              {missions.data.content.map((m) => (
                <tr key={m.id}>
                  <td>
                    <div className="flex items-center gap-2">
                      <StatusBadge domain="mission" value={m.type} />
                      <span className="font-semibold">{m.label ?? '—'}</span>
                    </div>
                    <p className="mt-1 text-xs text-slate-500">{t('missions.parcels', { count: m.parcelCount ?? 0 })}</p>
                  </td>
                  <td className="whitespace-nowrap">
                    {formatDate(m.scheduledDate)}
                    <p className="text-xs text-slate-500" dir="ltr">{m.windowStart ? `${formatTime(m.windowStart)}–${formatTime(m.windowEnd)}` : '—'}</p>
                  </td>
                  <td className="text-slate-600">{names[m.agencyId] ?? '—'}</td>
                  <td>
                    {m.assignment ? (
                      <>
                        <p className="font-medium">{m.assignment.driverName}</p>
                        <p className="flex items-center gap-1.5 text-xs text-slate-500">
                          <span className="ref">{m.assignment.vehiclePlate}</span>
                          <StatusBadge domain="assignment" value={m.assignment.status} />
                        </p>
                      </>
                    ) : (
                      <span className="text-slate-400">{t('missions.unassigned')}</span>
                    )}
                  </td>
                  <td><StatusBadge domain="missionStatus" value={m.status} />
                    {m.type === 'DELIVERY' && m.status === 'IN_PROGRESS' && m.scannedParcelCount > 0 && <p className="mt-1 text-xs font-semibold text-green-700">{t(m.deliveryDepartedAt ? 'directDelivery.departed' : m.retryOfMissionId ? 'deliveryFailure.retryLoaded' : 'directDelivery.loaded')}</p>}
                    {m.type === 'DELIVERY' && m.status === 'COMPLETED' && m.deliveryDepartedAt && <p className="mt-1 text-xs font-semibold text-green-700">{t('directDelivery.delivered')}</p>}
                  </td>
                  <td>
                    <div className="flex justify-end gap-1">
                      {writable && m.type === 'PICKUP' && m.status === 'COMPLETED' && m.parcelCount === 1 && m.transportLegId && m.assignment && (
                        <Button size="sm" variant="outline" onClick={() => setPlanningDelivery(m)}><CalendarClock className="size-3.5" aria-hidden />{t('directDelivery.plan')}</Button>
                      )}
                      {writable && modifiable(m) && (
                        <>
                          <Button size="sm" variant="outline" onClick={() => setAssigning(m)}>
                            <UserPlus className="size-3.5" aria-hidden />{m.assignment ? t('dispatch.reassign') : t('dispatch.assign')}
                          </Button>
                          <Button size="sm" variant="ghost" onClick={() => setForm({ mission: m })} aria-label={t('missions.reschedule')} title={t('missions.reschedule')}>
                            <CalendarClock className="size-4" aria-hidden />
                          </Button>
                          <Button size="sm" variant="ghost" onClick={() => setCancelling(m)} aria-label={t('missions.cancel')} title={t('missions.cancel')}>
                            <XCircle className="size-4 text-red-600" aria-hidden />
                          </Button>
                        </>
                      )}
                      <Button size="sm" variant="ghost" onClick={() => setDetails(m)} aria-label={t('missions.history')} title={t('missions.history')}>
                        <History className="size-4" aria-hidden />
                      </Button>
                    </div>
                  </td>
                </tr>
              ))}
            </Table>
            <Pager page={missions.data.page ?? page} totalPages={missions.data.totalPages} total={missions.data.totalElements} onChange={setPage} />
          </>
        )}
      </Card>

      {writable && (
        <>
          <MissionFormModal open={!!form} mission={form?.mission} sites={sites.data ?? []} tenantId={tenantId} onClose={closeForm} />
          <DeliveryFailuresModal open={failureQueue} tenantId={tenantId} drivers={drivers.data ?? []} vehicles={vehicles.data?.content ?? []} onClose={() => setFailureQueue(false)} />
          <DirectDeliveryModal mission={planningDelivery} tenantId={tenantId} onClose={() => setPlanningDelivery(null)} />
          <AssignModal mission={assigning} drivers={drivers.data ?? []} vehicles={vehicles.data?.content ?? []} tenantId={tenantId} onClose={() => setAssigning(null)} />
          <ReasonModal
            open={!!cancelling}
            title={t('missions.cancelTitle', { label: cancelling?.label ?? '' })}
            label={t('missions.cancelReason')}
            confirmLabel={t('missions.cancel')}
            loading={cancel.isPending}
            error={cancel.error}
            onClose={() => setCancelling(null)}
            onConfirm={(reason) => cancelling && cancel.mutate({ mission: cancelling, reason })}
          />
        </>
      )}
      <MissionDetails mission={details} siteName={names[details?.agencyId]} onClose={() => setDetails(null)} />
    </>
  )
}

/** Détail d'une mission et historique de ses affectations (refus, révocations). */
function MissionDetails({ mission: m, siteName, onClose }) {
  const { t } = useTranslation()
  return (
    <Modal open={!!m} onClose={onClose} title={m?.label ?? t('missions.mission')}>
      {m && (
        <div className="space-y-4 text-[13.5px]">
          <dl className="grid grid-cols-2 gap-3">
            <Item label={t('missions.type')}><StatusBadge domain="mission" value={m.type} /></Item>
            <Item label={t('common.status')}><StatusBadge domain="missionStatus" value={m.status} /></Item>
            <Item label={t('missions.scheduledDate')}>{formatDate(m.scheduledDate)}</Item>
            <Item label={t('missions.window')}><span dir="ltr">{m.windowStart ? `${formatTime(m.windowStart)}–${formatTime(m.windowEnd)}` : '—'}</span></Item>
            <Item label={t('missions.agency')}>{siteName ?? '—'}</Item>
            <Item label={t('missions.routeOrder')}>{m.routeOrder ?? '—'}</Item>
            {m.failureReason && <Item label={t('missions.failureReason')}>{t(m.type === 'PICKUP' && m.failureReason === 'ABSENT' ? 'failReason.PICKUP_ABSENT' : `failReason.${m.failureReason}`, { defaultValue: m.failureReason })}</Item>}
            {m.cancelReason && <Item label={t('missions.cancelReason')}>{m.cancelReason}</Item>}
          </dl>
          <div>
            <p className="mb-2 font-semibold">{t('missions.history')}</p>
            {[...(m.history ?? []), ...(m.assignment ? [m.assignment] : [])].length === 0 ? (
              <p className="text-slate-500">{t('missions.noHistory')}</p>
            ) : (
              <ol className="space-y-2 border-s-2 border-line ps-4">
                {[...(m.history ?? []), ...(m.assignment ? [m.assignment] : [])].map((a, i) => (
                  <li key={`${a.id}-${i}`}>
                    <div className="flex flex-wrap items-center gap-2">
                      <b>{a.driverName}</b>
                      <span className="ref">{a.vehiclePlate}</span>
                      <StatusBadge domain="assignment" value={a.status} />
                    </div>
                    <p className="text-xs text-slate-500">
                      {formatDate(a.assignedAt, { dateStyle: 'short', timeStyle: 'short' })}
                      {a.declineReason && ` · ${a.declineReason}`}
                    </p>
                  </li>
                ))}
              </ol>
            )}
          </div>
        </div>
      )}
    </Modal>
  )
}

function Item({ label, children }) {
  return (
    <div>
      <dt className="text-xs text-slate-500">{label}</dt>
      <dd className="mt-0.5 font-medium">{children}</dd>
    </div>
  )
}
