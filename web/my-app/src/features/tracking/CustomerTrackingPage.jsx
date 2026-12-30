import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { Link, useParams } from 'react-router'
import { ArrowLeft, ArrowRight, Package, RefreshCw } from 'lucide-react'
import { customerTrackingApi } from '@/api/endpoints'
import { useAuthStore } from '@/stores/authStore'
import { Card } from '@/components/ui/Card'
import { Button } from '@/components/ui/Button'
import { Pager } from '@/components/ui/Pager'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { formatDate } from '@/lib/format'
import ShipmentTrackingDetails from './ShipmentTrackingDetails'
import GuestLinkCard from './GuestLinkCard'

const dateTime = (value) => formatDate(value, { dateStyle: 'medium', timeStyle: 'short' }, Intl.DateTimeFormat().resolvedOptions().timeZone)

export default function CustomerTrackingPage({ pro = false }) {
  const { bookingId } = useParams()
  const user = useAuthStore(s => s.user?.id)
  const customer = useAuthStore(s => s.customer)
  const scope = [user, customer?.customerId, customer?.organization?.id, customer?.membershipStatus]
  const base = pro ? '/pro/shipments' : '/marketplace/my-shipments'
  const back = pro ? `${base}?tab=bookings` : base
  return <div className={pro ? 'space-y-5' : 'mx-auto max-w-4xl space-y-5 px-4 py-10 sm:px-6'}>
    {bookingId ? <History key={`${scope.join(':')}:${bookingId}`} scope={scope} bookingId={bookingId} back={back} />
      : <TrackingList key={scope.join(':')} scope={scope} base={base} />}
  </div>
}

function TrackingList({ scope, base }) {
  const { t } = useTranslation()
  const [page, setPage] = useState(0)
  const query = useQuery({ queryKey: ['customer-tracking-list', ...scope, page], queryFn: () => customerTrackingApi.list({ page, size: 20 }), retry: false, gcTime: 0 })
  return <>
    <h1 className="text-2xl font-bold text-ink sm:text-3xl">{t('customerTracking.myShipments')}</h1>
    <Card>
      {query.isPending ? <TableSkeleton /> : query.isError ? <ErrorState error={query.error} onRetry={query.refetch} />
        : query.data.content.length === 0 ? <EmptyState message={t('customerTracking.noShipments')} /> : <>
          <ul className="divide-y divide-line">
            {query.data.content.map(item => <li key={item.bookingId}>
              <Link className="flex flex-wrap items-center gap-3 rounded-xl py-4 hover:bg-slate-50 focus-visible:outline-brand" to={`${base}/${item.bookingId}`}>
                <span className="grid size-11 shrink-0 place-items-center rounded-xl bg-brand-soft text-brand"><Package className="size-5" aria-hidden /></span>
                <div className="min-w-0 flex-1"><p className="font-mono font-semibold" dir="ltr">{item.trackingNumber}</p><p className="text-sm text-slate-500"><bdi>{item.carrierName || t('customerTracking.unknown')}</bdi></p></div>
                <span className="text-sm text-slate-500">{dateTime(item.confirmedAt)}</span><ArrowRight className="size-4 text-brand rtl:rotate-180" aria-hidden />
              </Link>
            </li>)}
          </ul>
          <Pager page={query.data.page} totalPages={query.data.totalPages} total={query.data.totalElements} onChange={setPage} />
        </>}
    </Card>
  </>
}

function History({ scope, bookingId, back }) {
  const { t } = useTranslation()
  const query = useQuery({ queryKey: ['customer-tracking-history', ...scope, bookingId], queryFn: () => customerTrackingApi.history(bookingId), retry: false, gcTime: 0, refetchInterval: 30_000 })
  const data = query.data
  return <>
    <Link className="inline-flex items-center gap-2 text-sm font-semibold text-brand" to={back}><ArrowLeft className="size-4 rtl:rotate-180" aria-hidden />{t('customerTracking.myShipments')}</Link>
    <div className="flex flex-wrap items-center justify-between gap-3"><h1 className="text-2xl font-bold text-ink sm:text-3xl">{t('customerTracking.history')}</h1>
      <Button variant="outline" size="sm" onClick={() => query.refetch()} loading={query.isFetching}><RefreshCw className="size-4" aria-hidden />{t('operationalHistory.refresh')}</Button>
    </div>
    {query.isPending ? <Card><TableSkeleton /></Card> : query.isError ? <Card>{query.error.status === 404 ? <EmptyState message={t('customerTracking.notFound')} /> : <ErrorState error={query.error} onRetry={query.refetch} />}</Card> : <>
      <ShipmentTrackingDetails data={data} />
      <GuestLinkCard scope={scope} bookingId={bookingId} />
    </>}
  </>
}
