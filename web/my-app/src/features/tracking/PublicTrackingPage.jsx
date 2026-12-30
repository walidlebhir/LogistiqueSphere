import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Link, useLocation } from 'react-router'
import { useTranslation } from 'react-i18next'
import { CalendarClock, MapPin, PackageSearch, Search } from 'lucide-react'
import { publicTrackingApi } from '@/api/endpoints'
import { Card } from '@/components/ui/Card'
import { Button } from '@/components/ui/Button'
import { Field } from '@/components/ui/Field'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { formatDate } from '@/lib/format'
import { useAuthStore } from '@/stores/authStore'

const normalized = (value) => String(value ?? '').trim().toUpperCase()
const valid = (value) => /^LS[0-9]{12}$/.test(value)

export default function PublicTrackingPage() {
  const { t } = useTranslation()
  const { state } = useLocation()
  const initial = normalized(state?.trackingNumber)
  const [number, setNumber] = useState(initial)
  const [requested, setRequested] = useState(valid(initial) ? initial : '')
  const [invalid, setInvalid] = useState(Boolean(initial) && !valid(initial))
  const customer = useAuthStore(s => s.customer)
  const query = useQuery({ queryKey: ['public-tracking', requested], queryFn: () => publicTrackingApi.lookup(requested), enabled: Boolean(requested),
    retry: false, gcTime: 0, refetchOnWindowFocus: false, refetchOnReconnect: false })
  const submit = (e) => {
    e.preventDefault()
    const value = normalized(number)
    if (!valid(value)) { setInvalid(true); setRequested(''); return }
    setInvalid(false); setNumber(value)
    if (value === requested) query.refetch()
    else setRequested(value)
  }
  return <section className="mx-auto max-w-2xl px-4 py-12 sm:px-6 sm:py-16">
    <div className="mb-6 flex items-center gap-4"><span className="grid size-14 shrink-0 place-items-center rounded-2xl bg-brand-soft text-brand"><PackageSearch className="size-7" aria-hidden /></span>
      <div><h1 className="text-2xl font-bold text-ink sm:text-3xl">{t('customerTracking.publicTitle')}</h1><p className="mt-1 text-sm text-slate-600">{t('customerTracking.publicIntro')}</p></div>
    </div>
    <Card>
      <form onSubmit={submit} noValidate className="flex flex-col gap-3 sm:flex-row sm:items-start">
        <Field className="min-w-0 flex-1" label={t('operationalHistory.trackingNumber')} hint={t('customerTracking.trackingHint')} error={invalid ? t('customerTracking.invalid') : undefined}>
          <input className="input w-full font-mono" dir="ltr" value={number} maxLength={32} autoComplete="off" autoCapitalize="characters" spellCheck={false} required onChange={e => { setNumber(e.target.value); setInvalid(false); setRequested('') }} placeholder="LS123456789012" />
        </Field>
        <Button type="submit" className="sm:mt-6" loading={Boolean(requested) && query.isFetching}><Search className="size-4" aria-hidden />{t('customerTracking.search')}</Button>
      </form>
      {requested && <div className="mt-6 border-t border-line pt-5" aria-live="polite">
        {query.isFetching ? <TableSkeleton rows={2} /> : query.isError ? (
          query.error.status === 404 ? <EmptyState message={t('customerTracking.publicNotFound')} />
          : query.error.status === 429 ? <p role="alert" className="rounded-lg border border-orange-200 bg-orange-50 p-4 text-sm text-orange-900">{query.error.extra?.retryAfter ? t('customerTracking.rateLimited', { seconds: query.error.extra.retryAfter }) : t('customerTracking.rateLimitedGeneric')}</p>
          : query.error.status === 400 ? <p role="alert" className="text-sm text-red-600">{t('customerTracking.invalid')}</p>
          : <ErrorState error={query.error} onRetry={query.refetch} />
        ) : query.data && <div>
          <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl bg-slate-50 p-4"><p className="font-semibold">{t('operationalHistory.currentStatus')}</p><StatusBadge domain="shipment" value={query.data.status} /></div>
          <dl className="mt-4 grid gap-4 sm:grid-cols-2">
            <div><dt className="flex items-center gap-2 text-sm text-slate-500"><MapPin className="size-4" aria-hidden />{t('customerTracking.lastCity')}</dt><dd className="mt-1 font-semibold"><bdi>{query.data.lastCity || t('customerTracking.unknown')}</bdi></dd></div>
            <div><dt className="flex items-center gap-2 text-sm text-slate-500"><CalendarClock className="size-4" aria-hidden />{t('customerTracking.eta')}</dt><dd className="mt-1 font-semibold">{query.data.estimatedDeliveryAt ? formatDate(query.data.estimatedDeliveryAt, { dateStyle: 'medium', timeStyle: 'short' }, Intl.DateTimeFormat().resolvedOptions().timeZone) : t('customerTracking.unknown')}</dd></div>
          </dl>
        </div>}
      </div>}
    </Card>
    <p className="mt-4 text-sm text-slate-500">{t('customerTracking.publicPrivacy')} <Link to='/marketplace/my-shipments' className="font-semibold text-brand hover:underline">{t(customer ? 'customerTracking.myShipments' : 'landing.menu.login')}</Link></p>
  </section>
}
