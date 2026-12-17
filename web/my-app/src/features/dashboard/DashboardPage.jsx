import { Link } from 'react-router'
import { useTranslation } from 'react-i18next'
import { useQuery } from '@tanstack/react-query'
import { CalendarDays, CircleCheck, Clock, IdCard, Plus, Shuffle, Store, TriangleAlert, Truck, Users } from 'lucide-react'
import { PageHeader } from '@/components/ui/PageHeader'
import { Button } from '@/components/ui/Button'
import { Card } from '@/components/ui/Card'
import { KpiCard } from '@/components/ui/KpiCard'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { ProgressBar } from '@/components/ui/ProgressBar'
import { EmptyState, ErrorState, Skeleton } from '@/components/ui/States'
import { DonutChart } from '@/components/charts/DonutChart'
import { dispatchApi } from '@/api/endpoints'
import { keys } from '@/api/queryClient'
import { formatDate, formatNumber, formatTime } from '@/lib/format'
import { useTenant } from '@/lib/useTenant'
import { useToday } from '@/lib/useToday'
import { useAuthStore } from '@/stores/authStore'
import { useOverview, useUsage } from './api'
import { DocumentAlerts, QuotaList } from './widgets'

const MISSION_COLORS = { PLANNED: '#94A3B8', ASSIGNED: '#2563EB', IN_PROGRESS: '#F26B1D', COMPLETED: '#16A34A', FAILED: '#DC2626', CANCELLED: '#CBD5E1' }
const FLEET_COLORS = { AVAILABLE: '#16A34A', IN_USE: '#2563EB', MAINTENANCE: '#D97706', OUT_OF_SERVICE: '#DC2626' }

/**
 * Tableau de bord adapté au rôle :
 * - ADMIN, DISPATCHER, FLEET_MANAGER : opérations du jour (GET /operations/overview) ;
 * - ACCOUNTANT : quotas de l'abonnement ;
 * - autres rôles : raccourcis vers les modules autorisés.
 */
export default function DashboardPage() {
  const { t } = useTranslation()
  const { tenantId, membership, can } = useTenant()
  const user = useAuthStore((s) => s.user)
  const today = useToday()
  const overview = useOverview(tenantId, { enabled: can('overview.read') })
  const usage = useUsage(tenantId, { enabled: can('subscription.read') })

  return (
    <>
      <PageHeader
        title={t('dashboard.title')}
        subtitle={t('dashboard.subtitle', { name: user?.firstName ?? '', tenant: membership?.name, date: formatDate(today, { dateStyle: 'full' }) })}
        actions={
          can('missions.write') && (
            <Link to={`/t/${tenantId}/missions?new=1`}><Button><Plus className="size-4" aria-hidden />{t('missions.create')}</Button></Link>
          )
        }
      />

      {can('overview.read') ? (
        overview.isError ? (
          <Card><ErrorState error={overview.error} onRetry={overview.refetch} /></Card>
        ) : (
          <OperationsDashboard overview={overview.data} tenantId={tenantId} usage={can('subscription.read') ? usage : null} />
        )
      ) : (
        <div className="grid gap-5 xl:grid-cols-[1fr_360px]">
          <Shortcuts />
          {can('subscription.read') && <Card title={t('subscription.quotas')}><QuotaList query={usage} /></Card>}
        </div>
      )}
    </>
  )
}

function OperationsDashboard({ overview: o, tenantId, usage }) {
  const { t } = useTranslation()
  if (!o) {
    return (
      <div className="space-y-5">
        <div className="grid gap-5 sm:grid-cols-2 xl:grid-cols-4">{[1, 2, 3, 4].map((i) => <Skeleton key={i} className="h-[150px] rounded-2xl" />)}</div>
        <Skeleton className="h-80 rounded-2xl" />
      </div>
    )
  }
  const totalMissions = Object.values(o.missionsByStatus).reduce((a, b) => a + b, 0)
  const done = o.missionsByStatus.COMPLETED ?? 0
  return (
    <div className="space-y-5">
      <div className="grid gap-5 sm:grid-cols-2 xl:grid-cols-4">
        <KpiCard label={t('dashboard.kpiMissions')} value={formatNumber(totalMissions)} foot={t('dashboard.kpiMissionsFoot', { done })} icon={CalendarDays} tone="blue" />
        <KpiCard label={t('dashboard.kpiToPlan')} value={formatNumber(o.missionsToPlan)} foot={t('dashboard.kpiToPlanFoot')} icon={Clock} tone="orange" />
        <KpiCard label={t('dashboard.kpiFleet')} value={`${o.fleet.byStatus.AVAILABLE ?? 0} / ${o.fleet.total}`} foot={t('dashboard.kpiFleetFoot', { count: o.fleet.expiringDocuments })} icon={Truck} tone="green" />
        <KpiCard label={t('dashboard.kpiIncidents')} value={formatNumber(o.openIncidents)} foot={t('dashboard.kpiDriversFoot', { available: o.drivers.byAvailability.AVAILABLE ?? 0, total: o.drivers.total })} icon={TriangleAlert} tone="red" />
      </div>

      <div className="grid gap-5 xl:grid-cols-[1fr_360px]">
        <Card title={t('dashboard.missionsByStatus')} action={<Link to={`/t/${tenantId}/missions`} className="text-[13px] font-semibold text-brand">{t('common.seeAll')}</Link>}>
          <ul className="space-y-4">
            {Object.entries(o.missionsByStatus).map(([status, count]) => (
              <li key={status} className="grid grid-cols-[130px_1fr_40px] items-center gap-3 text-[13px]">
                <StatusBadge domain="missionStatus" value={status} />
                <ProgressBar value={count} max={Math.max(1, totalMissions)} color={MISSION_COLORS[status]} />
                <b className="text-end">{count}</b>
              </li>
            ))}
          </ul>
          <TodayMissions tenantId={tenantId} />
        </Card>

        <Card title={t('dashboard.fleetStatus')} action={<Link to={`/t/${tenantId}/fleet`} className="text-[13px] font-semibold text-brand">{t('common.details')}</Link>}>
          <DonutChart
            total={formatNumber(o.fleet.total)}
            caption={t('dashboard.vehicles')}
            segments={Object.entries(o.fleet.byStatus).map(([s, v]) => ({ label: s, value: v, color: FLEET_COLORS[s] }))}
          />
          <ul className="mt-4 space-y-2 text-[13px]">
            {Object.entries(o.fleet.byStatus).map(([s, v]) => (
              <li key={s} className="flex items-center gap-2">
                <span className="size-2.5 rounded-sm" style={{ background: FLEET_COLORS[s] }} aria-hidden />
                <span className="flex-1">{t(`status.vehicle.${s}`)}</span>
                <b>{v}</b>
              </li>
            ))}
          </ul>
          <div className="mt-5 border-t border-line pt-4">
            <p className="mb-2 text-[13px] font-semibold">{t('dashboard.driversToday')}</p>
            <ul className="flex flex-wrap gap-2">
              {Object.entries(o.drivers.byAvailability).map(([s, v]) => (
                <li key={s}><StatusBadge domain="availability" value={s} /> <b className="text-[13px]">{v}</b></li>
              ))}
            </ul>
          </div>
        </Card>
      </div>

      <div className="grid gap-5 xl:grid-cols-[1fr_360px]">
        <DocumentAlerts alerts={o.alerts} tenantId={tenantId} />
        {usage ? <Card title={t('subscription.quotas')}><QuotaList query={usage} /></Card> : <Shortcuts compact />}
      </div>
    </div>
  )
}

/** Prochaines missions du jour (5 premières, par créneau). */
function TodayMissions({ tenantId }) {
  const { t } = useTranslation()
  const today = useToday()
  const params = { from: today, to: today, size: 5 }
  const q = useQuery({ queryKey: keys.missions(tenantId, params), queryFn: () => dispatchApi.missions(tenantId, params) })
  return (
    <div className="mt-6 border-t border-line pt-4">
      <p className="mb-3 text-[13px] font-semibold">{t('dashboard.todayMissions')}</p>
      {q.isPending ? <Skeleton className="h-24" /> : q.isError ? <ErrorState error={q.error} onRetry={q.refetch} /> : q.data.content.length === 0 ? (
        <EmptyState message={t('missions.empty')} />
      ) : (
        <ul className="divide-y divide-line">
          {q.data.content.map((m) => (
            <li key={m.id} className="flex items-center gap-3 py-2.5 text-[13px]">
              <StatusBadge domain="mission" value={m.type} />
              <span className="min-w-0 flex-1 truncate font-semibold">{m.label ?? '—'}</span>
              <span className="hidden text-slate-500 sm:block" dir="ltr">{m.windowStart ? `${formatTime(m.windowStart)}–${formatTime(m.windowEnd)}` : '—'}</span>
              <span className="hidden w-32 truncate text-slate-500 md:block">{m.assignment?.driverName ?? '—'}</span>
              <StatusBadge domain="missionStatus" value={m.status} />
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

/** Raccourcis vers les modules autorisés pour le rôle courant. */
function Shortcuts({ compact = false }) {
  const { t } = useTranslation()
  const { tenantId, can } = useTenant()
  const links = [
    { to: 'incidents', icon: TriangleAlert, label: 'nav.incidents', show: can('incidents.read') },
    { to: 'marketplace', icon: Store, label: 'nav.marketplace', show: can('profile.read') },
    { to: 'sites', icon: Users, label: 'nav.sites', show: can('sites.read') },
    { to: 'dispatch', icon: Shuffle, label: 'nav.dispatch', show: can('missions.read') },
    { to: 'drivers', icon: IdCard, label: 'nav.drivers', show: can('drivers.read') },
    { to: 'account', icon: CircleCheck, label: 'nav.account', show: true },
  ].filter((l) => l.show)
  return (
    <Card title={t('dashboard.shortcuts')}>
      {!compact && <p className="-mt-2 mb-4 text-[13px] text-slate-500">{t('dashboard.shortcutsHint')}</p>}
      <ul className="grid gap-3 sm:grid-cols-2">
        {links.map((l) => (
          <li key={l.to}>
            <Link to={`/t/${tenantId}/${l.to}`} className="flex items-center gap-3 rounded-xl border border-line p-3.5 font-semibold hover:border-brand">
              <span className="grid size-9 place-items-center rounded-lg bg-brand-soft text-brand"><l.icon className="size-4" aria-hidden /></span>
              {t(l.label)}
            </Link>
          </li>
        ))}
      </ul>
    </Card>
  )
}
