import { useMemo, useState } from 'react'
import { Link } from 'react-router'
import { useTranslation } from 'react-i18next'
import { CalendarCheck, Clock, Shuffle, TriangleAlert, UserPlus, Users } from 'lucide-react'
import { PageHeader } from '@/components/ui/PageHeader'
import { Button } from '@/components/ui/Button'
import { Card } from '@/components/ui/Card'
import { KpiCard } from '@/components/ui/KpiCard'
import { Avatar } from '@/components/ui/Avatar'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { EmptyState, ErrorState, Skeleton } from '@/components/ui/States'
import { formatTime } from '@/lib/format'
import { useTenant } from '@/lib/useTenant'
import { useToday } from '@/lib/useToday'
import { useOverview } from '@/features/dashboard/api'
import { useMissions } from '@/features/missions/api'
import { AssignModal } from '@/features/missions/AssignModal'
import { useDrivers } from '@/features/drivers/api'
import { useVehicles } from '@/features/fleet/api'
import { useSites } from '@/features/sites/api'
import { useIncidents } from '@/features/incidents/api'
import { IncidentList } from '@/features/incidents/IncidentList'
import { DispatchMap } from './DispatchMap'
import { useDispatchNotifications } from './api'

const HOURS = [8, 10, 12, 14, 16, 18]
const COLORS = { ASSIGNED: 'bg-blue-500', IN_PROGRESS: 'bg-brand', COMPLETED: 'bg-green-600', FAILED: 'bg-red-600' }

/**
 * Centre de dispatch du jour (maquette 04, spec 06) :
 * indicateurs, missions à affecter, carte, planning par chauffeur, incidents ouverts, disponibilité.
 */
export default function DispatchPage() {
  const { t } = useTranslation()
  const { tenantId, can } = useTenant()
  const writable = can('missions.write')
  const alerts = useDispatchNotifications(tenantId, writable)
  const today = useToday()
  const overview = useOverview(tenantId)
  const missions = useMissions(tenantId, { from: today, to: today, size: 100 })
  const drivers = useDrivers(tenantId)
  const vehicles = useVehicles(tenantId, {}, { enabled: writable })
  const sites = useSites(tenantId)
  const incidents = useIncidents(tenantId, { status: 'OPEN' })
  const [assigning, setAssigning] = useState(null)

  const list = useMemo(() => missions.data?.content ?? [], [missions.data])
  const toPlan = list.filter((m) => m.status === 'PLANNED')
  const active = list.filter((m) => m.assignment && ['ASSIGNED', 'IN_PROGRESS'].includes(m.status))
  const hub = (sites.data ?? []).find((s) => s.kind === 'HUB')
  const o = overview.data

  return (
    <>
      <PageHeader title={t('dispatch.title')} subtitle={t('dispatch.subtitle')} />

      <div className="mb-5 grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        {o ? (
          <>
            <KpiCard compact label={t('dashboard.kpiToPlan')} value={o.missionsToPlan} icon={Clock} tone="orange" />
            <KpiCard compact label={t('dispatch.inProgress')} value={o.missionsByStatus.IN_PROGRESS ?? 0} icon={Shuffle} tone="blue" />
            <KpiCard compact label={t('dispatch.availableDrivers')} value={`${o.drivers.byAvailability.AVAILABLE ?? 0} / ${o.drivers.total}`} icon={Users} tone="green" />
            <KpiCard compact label={t('dashboard.kpiIncidents')} value={o.openIncidents} icon={TriangleAlert} tone="red" />
          </>
        ) : overview.isError ? (
          <Card className="sm:col-span-2 xl:col-span-4"><ErrorState error={overview.error} onRetry={overview.refetch} /></Card>
        ) : (
          [1, 2, 3, 4].map((i) => <Skeleton key={i} className="h-[72px] rounded-2xl" />)
        )}
      </div>

      {writable && <Card className="mb-5" title={t('dispatch.pickupAlerts')}>
        {alerts.isPending ? <Skeleton className="h-10" /> : alerts.isError ? <ErrorState error={alerts.error} onRetry={alerts.refetch} />
          : alerts.data.length === 0 ? <EmptyState message={t('myDay.noNotification')} /> : <ul className="max-h-48 space-y-2 overflow-auto">
          {alerts.data.map((notice) => <li key={notice.id} className="flex items-center justify-between gap-3 rounded-lg border border-line px-3 py-2 text-sm">
            <div><p>{t(`dispatch.pickupNotice.${notice.templateCode}`)}</p>
              {notice.failureReason && <p className="text-xs text-red-700">{t(notice.failureReason === 'ABSENT' ? 'failReason.PICKUP_ABSENT' : `failReason.${notice.failureReason}`, { defaultValue: notice.failureReason })}</p>}
              {notice.templateCode === 'PICKUP_FAILED' && <Link to={`/t/${tenantId}/pickup-planning`} className="text-xs font-semibold text-brand">{t('dispatch.replanPickup')}</Link>}
            </div>
            <span className="text-xs text-slate-500">{formatTime(notice.createdAt)}</span>
          </li>)}</ul>}
      </Card>}
      <div className="grid gap-5 xl:grid-cols-[1fr_380px]">
        <div className="space-y-5">
          <Card title={t('dispatch.map')}>
            <DispatchMap routes={active.map((m) => ({ id: m.id, label: m.label ?? m.type, driverName: m.assignment.driverName }))} hubName={hub?.name} />
          </Card>
          <Card title={t('dispatch.planning')}>
            {missions.isPending ? <Skeleton className="h-40" /> : missions.isError ? <ErrorState error={missions.error} onRetry={missions.refetch} /> : <Planning missions={list.filter((m) => m.assignment?.status === 'ACCEPTED')} />}
          </Card>
        </div>

        <div className="space-y-5">
          <Card
            title={<>{t('dispatch.toAssign')} <span className="rounded-full bg-brand-soft px-2 text-xs text-brand">{toPlan.length}</span></>}
            action={<Link to={`/t/${tenantId}/missions`} className="text-[13px] font-semibold text-brand">{t('common.seeAll')}</Link>}
          >
            {missions.isPending ? <Skeleton className="h-40" /> : toPlan.length === 0 ? (
              <EmptyState message={t('dispatch.allAssigned')} />
            ) : (
              <ul className="space-y-2.5">
                {toPlan.map((m) => (
                  <li key={m.id} className="rounded-xl border border-line p-3">
                    <div className="flex items-center gap-2">
                      <StatusBadge domain="mission" value={m.type} />
                      <span className="min-w-0 flex-1 truncate text-[13px] font-semibold">{m.label ?? '—'}</span>
                    </div>
                    <div className="mt-2 flex items-center justify-between gap-2 text-xs text-slate-500">
                      <span dir="ltr">{m.windowStart ? `${formatTime(m.windowStart)}–${formatTime(m.windowEnd)}` : '—'}</span>
                      {m.assignment?.status === 'PROPOSED' && <span>{t('dispatch.waitingDriver', { name: m.assignment.driverName })}</span>}
                      {writable && (
                        <Button size="sm" variant="outline" onClick={() => setAssigning(m)}>
                          <UserPlus className="size-3.5" aria-hidden />{m.assignment ? t('dispatch.reassign') : t('dispatch.assign')}
                        </Button>
                      )}
                    </div>
                  </li>
                ))}
              </ul>
            )}
          </Card>

          <Card title={t('dispatch.openIncidents')} action={<Link to={`/t/${tenantId}/incidents`} className="text-[13px] font-semibold text-brand">{t('common.seeAll')}</Link>}>
            {incidents.isPending ? <Skeleton className="h-24" /> : incidents.isError ? <ErrorState error={incidents.error} onRetry={incidents.refetch} /> : incidents.data.content.length === 0 ? (
              <EmptyState message={t('incidents.empty')} />
            ) : (
              <IncidentList incidents={incidents.data.content.slice(0, 4)} compact />
            )}
          </Card>

          <Card title={t('dispatch.drivers')}>
            {drivers.isPending ? <Skeleton className="h-32" /> : drivers.isError ? <ErrorState error={drivers.error} onRetry={drivers.refetch} /> : (
              <ul className="space-y-2.5">
                {drivers.data.map((d) => (
                  <li key={d.id} className="flex items-center gap-3 text-[13px]">
                    <Avatar name={d.fullName} size="sm" />
                    <div className="min-w-0 flex-1">
                      <p className="truncate font-semibold">{d.fullName}</p>
                      <p className="text-xs text-slate-500"><span className="ref">{d.currentVehiclePlate ?? '—'}</span> · {d.licenseCategories.join('/') || '—'}</p>
                    </div>
                    <StatusBadge domain="availability" value={d.availability} />
                  </li>
                ))}
              </ul>
            )}
          </Card>
        </div>
      </div>

      {writable && (
        <AssignModal mission={assigning} drivers={drivers.data ?? []} vehicles={vehicles.data?.content ?? []} tenantId={tenantId} onClose={() => setAssigning(null)} />
      )}
    </>
  )
}

/** Planning de la journée : une ligne par chauffeur, un bloc par mission (créneau 8 h – 20 h). */
function Planning({ missions }) {
  const { t } = useTranslation()
  const rows = useMemo(() => {
    const byDriver = new Map()
    for (const m of missions) {
      const k = m.assignment.driverId
      if (!byDriver.has(k)) byDriver.set(k, { name: m.assignment.driverName, plate: m.assignment.vehiclePlate, items: [] })
      byDriver.get(k).items.push(m)
    }
    return [...byDriver.entries()]
  }, [missions])

  if (rows.length === 0) return <EmptyState message={t('dispatch.noPlanning')} />
  const pos = (iso) => {
    const d = new Date(iso)
    return Math.min(100, Math.max(0, ((d.getHours() + d.getMinutes() / 60 - 8) / 12) * 100))
  }
  return (
    <div className="overflow-x-auto">
      <div className="min-w-[640px]" dir="ltr">
        <div className="flex ps-40 text-[11px] text-slate-400">
          {HOURS.map((h) => <span key={h} className="flex-1">{String(h).padStart(2, '0')}:00</span>)}
        </div>
        {rows.map(([id, r]) => (
          <div key={id} className="flex items-center border-t border-line py-2.5">
            <div className="w-40 shrink-0 pe-3">
              <p className="truncate text-[13px] font-semibold">{r.name}</p>
              <p className="ref text-xs">{r.plate}</p>
            </div>
            <div className="relative h-8 flex-1 rounded-md bg-canvas">
              {r.items.filter((m) => m.windowStart).map((m) => (
                <span
                  key={m.id}
                  title={`${m.label ?? ''} · ${t(`status.missionStatus.${m.status}`)}`}
                  className={`absolute top-1 h-6 truncate rounded px-1.5 text-[11px] font-semibold leading-6 text-white ${COLORS[m.status] ?? 'bg-slate-400'}`}
                  style={{ left: `${pos(m.windowStart)}%`, width: `${Math.max(4, pos(m.windowEnd) - pos(m.windowStart))}%` }}
                >
                  {m.label}
                </span>
              ))}
            </div>
          </div>
        ))}
        <p className="mt-3 flex items-center gap-1.5 text-xs text-slate-500"><CalendarCheck className="size-3.5" aria-hidden />{t('dispatch.planningHint')}</p>
      </div>
    </div>
  )
}
