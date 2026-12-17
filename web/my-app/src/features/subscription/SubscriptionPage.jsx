import { useTranslation } from 'react-i18next'
import { Gauge } from 'lucide-react'
import { PageHeader } from '@/components/ui/PageHeader'
import { Card } from '@/components/ui/Card'
import { KpiCard } from '@/components/ui/KpiCard'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { formatNumber } from '@/lib/format'
import { useTenant } from '@/lib/useTenant'
import { useUsage } from '@/features/dashboard/api'
import { QuotaList } from '@/features/dashboard/widgets'

/**
 * Abonnement : consommation des quotas du plan (GET /subscription/usage). Rôles : ACCOUNTANT (+ ADMIN).
 * Au-delà d'un quota, le serveur refuse les créations (403 QUOTA_EXCEEDED, message affiché dans le formulaire).
 */
export default function SubscriptionPage() {
  const { t } = useTranslation()
  const { tenantId } = useTenant()
  const usage = useUsage(tenantId)
  return (
    <>
      <PageHeader title={t('subscription.title')} subtitle={t('subscription.subtitle')} />
      <div className="mb-5 grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        {usage.isPending
          ? [1, 2, 3, 4].map((i) => <Skeleton key={i} className="h-[72px] rounded-2xl" />)
          : usage.isError
            ? null
            : usage.data.map((q) => (
                <KpiCard
                  key={q.metric}
                  compact
                  label={t(`quota.${q.metric}`, { defaultValue: q.metric })}
                  value={q.limit == null ? formatNumber(q.used) : `${formatNumber(Math.round(q.percentUsed ?? (q.used / q.limit) * 100))} %`}
                  icon={Gauge}
                  tone={q.limit != null && q.used >= q.limit ? 'red' : (q.percentUsed ?? 0) >= 80 ? 'amber' : 'green'}
                />
              ))}
      </div>
      <Card title={t('subscription.quotas')}>
        {usage.isError ? <ErrorState error={usage.error} onRetry={usage.refetch} /> : <QuotaList query={usage} />}
        <p className="mt-5 text-xs text-slate-500">{t('subscription.quotaHint')}</p>
      </Card>
    </>
  )
}
