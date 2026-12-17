import { useTranslation } from 'react-i18next'
import { Inbox, TriangleAlert } from 'lucide-react'
import { Button } from './Button'
import { cn } from '@/lib/cn'
import { errorMessage } from '@/lib/errorMessage'

/**
 * Les quatre états d'un écran (skill ui-feature) : chargement, erreur, vide, données.
 */
export function Skeleton({ className }) {
  return <div className={cn('animate-pulse rounded-lg bg-gradient-to-r from-slate-100 via-slate-200/70 to-slate-100', className)} aria-hidden />
}

export function TableSkeleton({ rows = 5 }) {
  const { t } = useTranslation()
  return (
    <div className="space-y-3" role="status" aria-label={t('common.loading')}>
      {Array.from({ length: rows }, (_, i) => (
        <Skeleton key={i} className="h-11 w-full" />
      ))}
    </div>
  )
}

export function ErrorState({ error, onRetry, className }) {
  const { t } = useTranslation()
  return (
    <div role="alert" aria-live="assertive" className={cn('flex animate-fade-in flex-col items-center gap-3 py-12 text-center', className)}>
      <span className="grid size-14 place-items-center rounded-2xl bg-red-50 text-red-600 ring-8 ring-red-50/50">
        <TriangleAlert className="size-6" aria-hidden />
      </span>
      <p className="text-[15px] font-bold">{t('common.errorTitle')}</p>
      <p className="max-w-md text-slate-500">{errorMessage(error)}</p>
      {error?.correlationId && (
        <p className="text-xs text-slate-400">{t('common.supportRef', { id: error.correlationId })}</p>
      )}
      {onRetry && (
        <Button variant="outline" size="sm" onClick={onRetry}>
          {t('common.retry')}
        </Button>
      )}
    </div>
  )
}

export function EmptyState({ message, action, className }) {
  const { t } = useTranslation()
  return (
    <div className={cn('flex animate-fade-in flex-col items-center gap-3 py-12 text-center', className)}>
      <span className="grid size-14 place-items-center rounded-2xl bg-gradient-to-br from-slate-50 to-slate-100 text-slate-400 ring-8 ring-slate-50">
        <Inbox className="size-6" aria-hidden />
      </span>
      <p className="text-[15px] font-bold">{t('common.emptyTitle')}</p>
      {message && <p className="max-w-md text-slate-500">{message}</p>}
      {action}
    </div>
  )
}
