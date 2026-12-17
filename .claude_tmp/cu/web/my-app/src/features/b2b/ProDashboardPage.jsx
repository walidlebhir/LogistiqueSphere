import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { Download, FileWarning, Layers, Package, Plus, Upload, Wallet } from 'lucide-react'
import { PageHeader } from '@/components/ui/PageHeader'
import { Button } from '@/components/ui/Button'
import { Card } from '@/components/ui/Card'
import { KpiCard } from '@/components/ui/KpiCard'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { AreaChart } from '@/components/charts/AreaChart'
import { b2bApi } from '@/api/endpoints'
import { errorMessage } from '@/lib/errorMessage'
import { formatDate, formatMoney, formatNumber } from '@/lib/format'
import { toast } from '@/stores/toastStore'
import { useAuthStore } from '@/stores/authStore'
import { useB2bDashboard } from './api'
import { PeriodFilter } from './PeriodFilter'
import { defaultPeriod } from './period'

const STATUSES = ['READY', 'BOOKED', 'CANCELLED']

/**
 * Tableau de bord du client professionnel (US-B2B-08) : volumes par jour, répartition par statut et par
 * canal (CSV / API), montants COD à collecter et valeur déclarée par devise, export CSV de la période.
 */
export default function ProDashboardPage() {
  const { t } = useTranslation()
  const customer = useAuthStore((s) => s.customer)
  const [period, setPeriod] = useState(defaultPeriod)
  const [exporting, setExporting] = useState(false)
  const dashboard = useB2bDashboard(period)
  const d = dashboard.data

  const exportCsv = async () => {
    setExporting(true)
    try {
      await b2bApi.exportCsv(period)
    } catch (e) {
      toast.error(errorMessage(e))
    } finally {
      setExporting(false)
    }
  }

  const money = (list) => (list?.length ? list.map((a) => formatMoney(a.amount, a.currency)).join(' · ') : formatMoney(0))

  return (
    <>
      <PageHeader
        title={t('pro.dashboard.title', { name: customer?.firstName ?? '' })}
        subtitle={customer?.organization?.legalName}
        actions={
          <>
            <Button variant="outline" loading={exporting} onClick={exportCsv}><Download className="size-4" aria-hidden />{t('pro.dashboard.export')}</Button>
            <Link to="/pro/shipments?import=1"><Button variant="outline"><Upload className="size-4" aria-hidden />{t('pro.shipments.import')}</Button></Link>
            {/* Accès rapide : un seul colis, sans fichier */}
            <Link to="/pro/shipments?new=1"><Button><Plus className="size-4" aria-hidden />{t('pro.newShipment.button')}</Button></Link>
          </>
        }
      />
      <div className="mb-5"><PeriodFilter value={period} onChange={setPeriod} /></div>

      {dashboard.isError ? (
        <ErrorState error={dashboard.error} onRetry={dashboard.refetch} />
      ) : !d ? (
        <div className="grid gap-4 md:grid-cols-4">{[1, 2, 3, 4].map((i) => <Skeleton key={i} className="h-32 rounded-2xl" />)}</div>
      ) : (
        <>
          <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <KpiCard label={t('pro.dashboard.total')} value={formatNumber(d.totalRequests)} icon={Package} tone="blue"
              foot={t('pro.dashboard.bySource', { csv: d.bySource?.CSV ?? 0, api: d.bySource?.API ?? 0, manual: d.bySource?.MANUAL ?? 0 })} />
            <KpiCard label={t('pro.dashboard.ready')} value={formatNumber(d.byStatus?.READY ?? 0)} icon={Layers} tone="orange"
              foot={t('pro.dashboard.booked', { count: d.byStatus?.BOOKED ?? 0 })} />
            <KpiCard label={t('pro.dashboard.cod')} value={money(d.codToCollect)} icon={Wallet} tone="green"
              foot={t('pro.dashboard.codCount', { count: d.codToCollect?.reduce((s, a) => s + a.count, 0) ?? 0 })} />
            <KpiCard label={t('pro.dashboard.imports')} value={formatNumber(d.importBatches)} icon={FileWarning} tone={d.importErrors ? 'amber' : 'blue'}
              foot={t('pro.dashboard.importErrors', { count: d.importErrors })} />
          </div>

          <div className="mt-5 grid gap-5 xl:grid-cols-[2fr_1fr]">
            <Card title={t('pro.dashboard.perDay')}>
              {d.perDay?.length ? (
                <AreaChart
                  ariaLabel={t('pro.dashboard.perDay')}
                  series={[{ values: d.perDay.map((p) => p.count), color: '#F26B1D', fill: true }]}
                  // Environ sept étiquettes : l'axe reste lisible sur une période longue.
                  labels={d.perDay.map((p, i) => (i % Math.ceil(d.perDay.length / 7) === 0 ? formatDate(p.date, { day: '2-digit', month: '2-digit' }) : ''))}
                />
              ) : (
                <p className="py-10 text-center text-sm text-slate-500">{t('pro.dashboard.noData')}</p>
              )}
            </Card>
            <Card title={t('pro.dashboard.byStatus')}>
              <ul className="space-y-3">
                {STATUSES.map((s) => {
                  const n = d.byStatus?.[s] ?? 0
                  const pct = d.totalRequests ? Math.round((n * 100) / d.totalRequests) : 0
                  return (
                    <li key={s}>
                      <div className="mb-1 flex justify-between text-[13px]"><span>{t(`status.shipmentRequest.${s}`)}</span><b>{n}</b></div>
                      <div className="h-2 rounded-full bg-canvas"><div className="h-2 rounded-full bg-brand" style={{ width: `${pct}%` }} /></div>
                    </li>
                  )
                })}
              </ul>
              <p className="mt-5 text-xs text-slate-500">{t('pro.dashboard.declared')} : <b>{money(d.declaredValue)}</b></p>
              <p className="mt-1 text-xs text-slate-400">{t('pro.dashboard.periodNote', { from: formatDate(d.from), to: formatDate(d.to) })}</p>
            </Card>
          </div>
        </>
      )}
    </>
  )
}
