import { useEffect, useState } from 'react'
import { useLocation } from 'react-router'
import { useTranslation } from 'react-i18next'
import { ShieldCheck, RefreshCw } from 'lucide-react'
import { guestTrackingApi } from '@/api/endpoints'
import { Card } from '@/components/ui/Card'
import { Button } from '@/components/ui/Button'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import ShipmentTrackingDetails from './ShipmentTrackingDetails'

export default function GuestTrackingPage() {
  const { t } = useTranslation()
  const { hash } = useLocation()
  const token = new URLSearchParams(hash.slice(1)).get('token') ?? ''
  const valid = /^[A-Za-z0-9_-]{43}$/.test(token)
  const [attempt, setAttempt] = useState(0)
  const [result, setResult] = useState(null)
  useEffect(() => {
    if (!valid) return
    // The fragment never reaches the web server. The bearer credential is not a React Query key or persisted.
    const abort = new AbortController()
    guestTrackingApi.lookup(token, abort.signal).then(data => {
      if (!abort.signal.aborted) setResult({ token, attempt, data })
    }).catch(error => {
      if (!abort.signal.aborted) setResult({ token, attempt, error })
    })
    return () => abort.abort()
  }, [token, valid, attempt])
  const current = result?.token === token && result.attempt === attempt ? result : null
  const retry = () => setAttempt(n => n + 1)
  return <section className="mx-auto max-w-3xl space-y-5 px-4 py-10 sm:px-6 sm:py-14">
    <div className="flex flex-wrap items-center justify-between gap-3">
      <div className="flex items-center gap-3"><span className="grid size-12 shrink-0 place-items-center rounded-xl bg-brand-soft text-brand"><ShieldCheck className="size-6" aria-hidden /></span><div><h1 className="text-2xl font-bold text-ink sm:text-3xl">{t('guestTracking.title')}</h1><p className="mt-1 text-sm text-slate-600">{t('guestTracking.intro')}</p></div></div>
      {valid && current?.data && <Button variant="outline" size="sm" onClick={retry}><RefreshCw className="size-4" aria-hidden />{t('operationalHistory.refresh')}</Button>}
    </div>
    {!valid || current?.error?.status === 404 ? <Card><EmptyState message={t('guestTracking.unavailable')} /></Card>
      : !current ? <Card><TableSkeleton rows={3} /></Card>
      : current.error ? <Card>{current.error.status === 429 ? <p role="alert" className="rounded-lg border border-orange-200 bg-orange-50 p-4 text-sm text-orange-900">{current.error.extra?.retryAfter ? t('customerTracking.rateLimited', { seconds: current.error.extra.retryAfter }) : t('customerTracking.rateLimitedGeneric')}</p> : <ErrorState error={current.error} onRetry={retry} />}</Card>
      : <ShipmentTrackingDetails data={current.data} />}
    <p className="text-sm text-slate-500">{t('guestTracking.privacy')}</p>
  </section>
}
