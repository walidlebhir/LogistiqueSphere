import { Link } from 'react-router'
import { useTranslation } from 'react-i18next'
import { FileText, IdCard, ShieldAlert } from 'lucide-react'
import { Card } from '@/components/ui/Card'
import { Badge } from '@/components/ui/Badge'
import { ProgressBar } from '@/components/ui/ProgressBar'
import { EmptyState, ErrorState, Skeleton } from '@/components/ui/States'
import { formatDate, formatNumber } from '@/lib/format'

/** Jauges de quotas (QuotaUsageView[]) : réutilisées par le tableau de bord et la page Abonnement. */
export function QuotaList({ query }) {
  const { t } = useTranslation()
  if (query.isPending) return <Skeleton className="h-40" />
  if (query.isError) return <ErrorState error={query.error} onRetry={query.refetch} />
  return (
    <ul className="space-y-3.5">
      {query.data.map((q) => (
        <li key={q.metric}>
          <div className="mb-1.5 flex justify-between text-[13px]">
            <span>{t(`quota.${q.metric}`, { defaultValue: q.metric })}</span>
            <b dir="ltr">{formatNumber(q.used)} / {q.limit == null ? '∞' : formatNumber(q.limit)}</b>
          </div>
          <ProgressBar value={q.limit == null ? 0 : q.used} max={q.limit ?? 1} />
        </li>
      ))}
    </ul>
  )
}

const ALERT_ICON = { INSURANCE: FileText, TECHNICAL_INSPECTION: ShieldAlert, DRIVING_LICENSE: IdCard }
const SEVERITY_TONE = { EXPIRED: 'red', CRITICAL: 'orange', WARNING: 'amber' }

/** Alertes documentaires (DocumentAlert[] : assurances, visites techniques, permis). */
export function DocumentAlerts({ alerts, tenantId, isPending, error, onRetry, title }) {
  const { t } = useTranslation()
  return (
    <Card title={title ?? t('dashboard.alerts')}>
      {isPending ? (
        <Skeleton className="h-36" />
      ) : error ? (
        <ErrorState error={error} onRetry={onRetry} />
      ) : !alerts?.length ? (
        <EmptyState message={t('dashboard.noAlerts')} />
      ) : (
        <ul className="grid gap-3 sm:grid-cols-2">
          {alerts.map((a) => {
            const Icon = ALERT_ICON[a.document] ?? FileText
            return (
              <li key={`${a.subjectId}-${a.document}`}>
                <Link
                  to={`/t/${tenantId}/${a.subjectType === 'DRIVER' ? 'drivers' : 'fleet'}`}
                  className="flex items-center gap-3 rounded-xl border border-line p-3.5 hover:border-brand"
                >
                  <span className="grid size-10 shrink-0 place-items-center rounded-lg bg-brand-soft text-brand"><Icon className="size-5" aria-hidden /></span>
                  <div className="min-w-0 flex-1">
                    <p className="font-semibold">{t(`documents.${a.document}`)}</p>
                    <p className="truncate text-xs text-slate-500"><bdi>{a.label}</bdi> · {formatDate(a.expiresOn)}</p>
                  </div>
                  <Badge tone={SEVERITY_TONE[a.severity]}>
                    {a.daysLeft < 0 ? t('fleet.expired') : t('fleet.inDays', { days: a.daysLeft })}
                  </Badge>
                </Link>
              </li>
            )
          })}
        </ul>
      )}
    </Card>
  )
}
