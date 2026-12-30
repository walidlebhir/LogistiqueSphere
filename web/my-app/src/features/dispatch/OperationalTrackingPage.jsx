import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { Link, useParams, useSearchParams } from 'react-router'
import { ArrowLeft, FileDown, Package, RefreshCw, Search, Truck } from 'lucide-react'
import { dispatchApi } from '@/api/endpoints'
import { useTenant } from '@/lib/useTenant'
import { useAuthStore } from '@/stores/authStore'
import { usePickupPlanningTenant } from './api'
import { useSites, siteNames } from '@/features/sites/api'
import { PageHeader } from '@/components/ui/PageHeader'
import { Card } from '@/components/ui/Card'
import { Button } from '@/components/ui/Button'
import { Table } from '@/components/ui/Table'
import { Pager } from '@/components/ui/Pager'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { formatDate } from '@/lib/format'
import { errorMessage } from '@/lib/errorMessage'

const DATE_TIME = { dateStyle: 'short', timeStyle: 'medium' }
const textDate = (iso, zone) => formatDate(iso, DATE_TIME, zone)

export default function OperationalTrackingPage() {
  const { tenantId, role, membership } = useTenant()
  const { shipmentId } = useParams()
  const userId = useAuthStore(s => s.user?.id)
  const access = [userId, role, membership?.agencyId ?? null]
  const tenant = usePickupPlanningTenant(tenantId)
  const sites = useSites(tenantId)
  const names = siteNames(sites.data)
  const common = { tenantId, access, zone: tenant.data?.timezone, names }
  return shipmentId
    ? <TrackingDetail key={`${access.join(':')}:${shipmentId}`} shipmentId={shipmentId} {...common} />
    : <TrackingList key={`${tenantId}:${access.join(':')}`} {...common} />
}

function TrackingList({ tenantId, access, zone, names }) {
  const { t } = useTranslation()
  const [search, setSearch] = useSearchParams()
  const tracking = search.get('tracking') ?? ''
  const [draft, setDraft] = useState(tracking)
  const page = Math.max(0, Number.parseInt(search.get('page') ?? '0', 10) || 0)
  const query = useQuery({
    queryKey: ['tenant', tenantId, 'operational-shipments', access, tracking, page],
    queryFn: () => dispatchApi.operationsShipments(tenantId, { tracking, page, size: 20 }),
    staleTime: 0, refetchInterval: 30_000,
  })
  const apply = e => {
    e.preventDefault()
    setSearch(draft.trim() ? { tracking: draft.trim() } : {})
  }
  const pageChange = next => setSearch({ ...(tracking ? { tracking } : {}), ...(next ? { page: String(next) } : {}) })
  return <>
    <PageHeader title={t('operationalHistory.title')} subtitle={t('operationalHistory.subtitle')} />
    <Card>
      <form className="mb-5 flex flex-wrap items-end gap-2" onSubmit={apply}>
        <label className="min-w-0 flex-1 sm:max-w-md">
          <span className="label">{t('operationalHistory.trackingNumber')}</span>
          <input className="input" value={draft} maxLength={100} dir="ltr" onChange={e => setDraft(e.target.value)} placeholder={t('operationalHistory.searchPlaceholder')} />
        </label>
        <Button type="submit"><Search className="size-4" aria-hidden />{t('common.search')}</Button>
        {tracking && <Button variant="outline" onClick={() => { setDraft(''); setSearch({}) }}>{t('operationalHistory.reset')}</Button>}
      </form>
      {query.isPending ? <TableSkeleton /> : query.isError ? <ErrorState error={query.error} onRetry={query.refetch} /> :
        !query.data.content.length ? <EmptyState message={t('operationalHistory.emptyShipments')} /> : <>
          <Table minWidth={680} columns={[
            { label: t('operationalHistory.trackingNumber') }, { label: t('operationalHistory.route') },
            { label: t('missions.agency') }, { label: t('common.status') }, { label: t('operationalHistory.updatedAt') },
          ]}>
            {query.data.content.map(row => <tr key={row.id}>
              <td><Link className="font-mono font-semibold text-brand hover:underline" dir="ltr" to={`/t/${tenantId}/tracking/${row.id}`}>{row.trackingNumber}</Link></td>
              <td><p>{row.originCity ?? '-'}</p><p className="text-xs text-slate-500">{row.destinationCity ?? '-'}</p></td>
              <td>{names[row.agencyId] ?? '-'}</td>
              <td><StatusBadge domain="shipment" value={row.status} /></td>
              <td>{textDate(row.updatedAt, zone)}</td>
            </tr>)}
          </Table>
          <Pager page={query.data.page} totalPages={query.data.totalPages} total={query.data.totalElements} onChange={pageChange} />
        </>}
    </Card>
  </>
}

function TrackingDetail({ tenantId, shipmentId, access, zone, names }) {
  const { t } = useTranslation()
  const [busy, setBusy] = useState(null)
  const [proofError, setProofError] = useState('')
  const query = useQuery({
    queryKey: ['tenant', tenantId, 'operational-shipment-history', access, shipmentId],
    queryFn: () => dispatchApi.shipmentHistory(tenantId, shipmentId), staleTime: 0, refetchInterval: 30_000,
  })
  const download = async (missionId, proof) => {
    setProofError(''); setBusy(proof.id)
    try {
      const blob = await dispatchApi.historyProof(tenantId, missionId, proof)
      if (!(blob instanceof Blob) || !['image/png', 'image/jpeg'].includes(blob.type)) throw new Error('Invalid proof format')
      const url = URL.createObjectURL(blob)
      const link = document.createElement('a')
      link.href = url; link.download = `${proof.kind.toLowerCase()}.${blob.type === 'image/png' ? 'png' : 'jpg'}`
      link.click()
      setTimeout(() => URL.revokeObjectURL(url), 1000)
    } catch (error) { setProofError(errorMessage(error)) }
    finally { setBusy(null) }
  }
  const data = query.data
  return <>
    <PageHeader title={data ? data.shipment.trackingNumber : t('operationalHistory.title')}
      subtitle={t('operationalHistory.detail')}
      actions={<div className="flex flex-wrap gap-2">
        <Link className="inline-flex items-center gap-2 rounded-lg border border-line bg-white px-3 py-2 text-sm font-semibold" to={`/t/${tenantId}/tracking`}>
          <ArrowLeft className="size-4 rtl:rotate-180" aria-hidden />{t('operationalHistory.back')}
        </Link>
        <Button variant="outline" onClick={() => query.refetch()} loading={query.isFetching}><RefreshCw className="size-4" aria-hidden />{t('operationalHistory.refresh')}</Button>
      </div>} />
    {query.isPending ? <Card><TableSkeleton /></Card> : query.isError ? <Card><ErrorState error={query.error} onRetry={query.refetch} /></Card> :
      <div className="space-y-5">
        <Card>
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div>
              <h2 className="text-sm font-medium text-slate-500">{t('operationalHistory.currentStatus')}</h2>
              <div className="mt-2"><StatusBadge domain="shipment" value={data.shipment.status} /></div>
              <p className="mt-2 text-sm text-slate-500">{textDate(data.shipment.updatedAt, zone)}</p>
            </div>
            <div className="grid gap-2 text-sm sm:grid-cols-2">
              <div><span className="label">{t('operationalHistory.route')}</span>{data.shipment.originCity ?? '-'} / {data.shipment.destinationCity ?? '-'}</div>
              <div><span className="label">{t('missions.agency')}</span>{names[data.shipment.agencyId] ?? '-'}</div>
            </div>
          </div>
        </Card>
        <div className="grid gap-5 lg:grid-cols-[minmax(0,1.3fr)_minmax(0,1fr)]">
          <Card>
            <h2 className="mb-4 font-bold">{t('operationalHistory.timeline')}</h2>
            {!data.events.length ? <EmptyState message={t('operationalHistory.emptyEvents')} /> :
              <ol className="ms-2 space-y-4 border-s-2 border-line ps-4">
                {data.events.map(event => {
                  const mission = data.missions.find(m => m.id === event.missionId)
                  const parcel = data.parcels.find(p => p.id === event.parcelId)
                  const segment = data.segments.find(s => s.id === event.transportLegId)
                  return <li key={event.id} className="relative rounded-xl border border-line p-3">
                    <span className="absolute -start-[22px] top-4 size-3 rounded-full border-2 border-white bg-brand" aria-hidden />
                    <div className="flex flex-wrap items-start justify-between gap-1">
                      <h3 className="font-semibold">{t(`operationalHistory.event.${event.type}`)}</h3>
                      <span className="text-xs text-slate-500">{t(`operationalHistory.source.${event.source}`)}</span>
                    </div>
                    <dl className="mt-2 grid gap-2 text-xs sm:grid-cols-2">
                      <div><dt className="text-slate-500">{t('operationalHistory.occurredAt')}</dt><dd><time dateTime={event.occurredAt}>{textDate(event.occurredAt, zone)}</time></dd></div>
                      <div><dt className="text-slate-500">{t('operationalHistory.receivedAt')}</dt><dd><time dateTime={event.receivedAt}>{textDate(event.receivedAt, zone)}</time></dd></div>
                      {event.actorEmployeeId && <div className="min-w-0"><dt className="text-slate-500">{t('operationalHistory.actor')}</dt><dd className="break-all"><bdi>{event.actorName || event.actorEmployeeId}</bdi></dd></div>}
                      {mission && <div><dt className="text-slate-500">{t('missions.mission')}</dt><dd>{mission.label || t(`status.mission.${mission.type}`)}</dd></div>}
                      {parcel && <div><dt className="text-slate-500">{t('operationalHistory.parcel')}</dt><dd dir="ltr" className="font-mono">{parcel.barcode}</dd></div>}
                      {segment && <div><dt className="text-slate-500">{t('operationalHistory.segment')}</dt><dd>{t('operationalHistory.segmentNumber', { number: segment.sequence })}</dd></div>}
                    </dl>
                    {event.condition && <p className="mt-2 text-sm">{t(event.condition === 'GOOD' ? 'pickupExecution.good' : 'pickupExecution.damaged')}</p>}
                    {event.reason && <p className="mt-2 text-sm font-medium text-red-700">{t(mission?.type === 'PICKUP' && event.reason === 'ABSENT' ? 'failReason.PICKUP_ABSENT' : `failReason.${event.reason}`)}</p>}
                    {event.comment && <p className="mt-1 whitespace-pre-wrap break-words text-sm">{event.comment}</p>}
                    {event.proofs.length > 0 && <div className="mt-3 flex flex-wrap gap-2">
                      {event.proofs.map(proof => <Button key={proof.id} size="sm" variant="outline" disabled={busy !== null} loading={busy === proof.id} onClick={() => download(event.missionId, proof)}>
                        <FileDown className="size-4" aria-hidden />{t(`operationalHistory.proof.${proof.kind}`)}
                      </Button>)}
                    </div>}
                  </li>
                })}
              </ol>}
            {proofError && <p role="alert" className="mt-3 rounded bg-red-50 p-2 text-sm text-red-700">{proofError}</p>}
          </Card>
          <div className="min-w-0 space-y-5">
            <Card>
              <h2 className="mb-3 flex items-center gap-2 font-bold"><Package className="size-4" aria-hidden />{t('operationalHistory.parcels')}</h2>
              {!data.parcels.length ? <EmptyState message={t('operationalHistory.emptyParcels')} /> :
                <div className="space-y-2">{data.parcels.map(p => <div key={p.id} className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-line p-2">
                  <span dir="ltr" className="font-mono text-xs">{p.barcode}</span><StatusBadge domain="shipment" value={p.status} />
                </div>)}</div>}
            </Card>
            <Card>
              <h2 className="mb-3 flex items-center gap-2 font-bold"><Truck className="size-4" aria-hidden />{t('operationalHistory.segments')}</h2>
              {!data.segments.length ? <EmptyState message={t('operationalHistory.emptySegments')} /> :
                <div className="space-y-3">{data.segments.map(segment => <article key={segment.id} className="rounded-lg border border-line p-3 text-sm">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <strong>{t('operationalHistory.segmentNumber', { number: segment.sequence })}</strong>
                    <span className="rounded bg-slate-100 px-2 py-1 text-xs font-medium">{t(`operationalHistory.legStatus.${segment.status}`)}</span>
                  </div>
                  <p className="mt-1 text-slate-500">{t(`operationalHistory.transport.${segment.transportMode}`)}</p>
                  {[[segment.plannedDeparture, 'plannedDeparture'], [segment.plannedArrival, 'plannedArrival'], [segment.actualDeparture, 'actualDeparture'], [segment.actualArrival, 'actualArrival']].map(([date, key]) =>
                    date && <p key={key} className="mt-1 text-xs">{t(`operationalHistory.${key}`)}: {textDate(date, zone)}</p>)}
                </article>)}</div>}
            </Card>
            <Card>
              <h2 className="mb-3 font-bold">{t('operationalHistory.missions')}</h2>
              {!data.missions.length ? <EmptyState message={t('operationalHistory.emptyMissions')} /> :
                <div className="space-y-3">{data.missions.map(m => <article key={m.id} className="rounded-lg border border-line p-3">
                  <div className="flex flex-wrap items-center gap-2">
                    <StatusBadge domain="mission" value={m.type} /><StatusBadge domain="missionStatus" value={m.status} />
                  </div>
                  {m.label && <p className="mt-2 break-words text-sm font-semibold">{m.label}</p>}
                  <p className="mt-1 text-xs text-slate-500">{formatDate(m.scheduledDate, { dateStyle: 'medium' }, zone)}{m.retryOfMissionId && <> · {t('operationalHistory.retryMission')}</>}</p>
                  {m.failureReason && <p className="mt-1 text-xs text-red-700">{t(m.type === 'PICKUP' && m.failureReason === 'ABSENT' ? 'failReason.PICKUP_ABSENT' : `failReason.${m.failureReason}`)}</p>}
                  {m.cancelReason && <p className="mt-1 text-xs">{t('missions.cancelReason')}: {m.cancelReason}</p>}
                  <h3 className="mt-3 text-xs font-semibold">{t('operationalHistory.assignments')}</h3>
                  {!m.history.length ? <p className="mt-1 text-xs text-slate-500">{t('missions.noHistory')}</p> : <ul className="mt-2 space-y-2">
                    {m.history.map(a => <li key={a.id} className="rounded bg-slate-50 p-2 text-xs">
                      <div className="flex flex-wrap items-center justify-between gap-1"><bdi>{a.driverName ?? '-'}</bdi><StatusBadge domain="assignment" value={a.status} /></div>
                      <p className="mt-1"><bdi dir="ltr">{a.vehiclePlate ?? '-'}</bdi></p>
                      <p className="mt-1 text-slate-500">{t('operationalHistory.assignedAt')}: {textDate(a.assignedAt, zone)}</p>
                      {a.respondedAt && <p className="text-slate-500">{t('operationalHistory.respondedAt')}: {textDate(a.respondedAt, zone)}</p>}
                      {a.declineReason && <p className="mt-1 break-words">{a.declineReason}</p>}
                    </li>)}
                  </ul>}
                </article>)}</div>}
            </Card>
          </div>
        </div>
      </div>}
  </>
}
