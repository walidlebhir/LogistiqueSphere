import { useTranslation } from 'react-i18next'
import { CheckCircle2, Truck } from 'lucide-react'
import { Card } from '@/components/ui/Card'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { EmptyState } from '@/components/ui/States'
import { formatDate } from '@/lib/format'

const dateTime = (value) => formatDate(value, { dateStyle: 'medium', timeStyle: 'short' }, Intl.DateTimeFormat().resolvedOptions().timeZone)

export default function ShipmentTrackingDetails({ data }) {
  const { t } = useTranslation()
  return <>
      <Card>
        <div className="flex flex-wrap items-center justify-between gap-4 border-b border-line pb-4">
          <div><p className="text-xs text-slate-500">{t('operationalHistory.trackingNumber')}</p><p className="mt-1 break-all font-mono text-lg font-bold" dir="ltr">{data.trackingNumber}</p></div>
          <StatusBadge domain="shipment" value={data.status} />
        </div>
        <dl className="grid gap-4 pt-4 sm:grid-cols-2">
          <div><dt className="flex items-center gap-2 text-sm text-slate-500"><Truck className="size-4" aria-hidden />{t('customerTracking.carrier')}</dt><dd className="mt-1 font-semibold"><bdi>{data.carrierName || t('customerTracking.unknown')}</bdi></dd></div>
          <div><dt className="text-sm text-slate-500">{t('customerTracking.eta')}</dt><dd className="mt-1 font-semibold">{data.estimatedDeliveryAt ? dateTime(data.estimatedDeliveryAt) : t('customerTracking.unknown')}</dd></div>
        </dl>
      </Card>
      <Card>
        <h2 className="mb-4 text-base font-bold">{t('customerTracking.timeline')}</h2>
        {data.events.length === 0 ? <EmptyState message={t('customerTracking.noEvents')} /> : <ol className="ms-2 space-y-5 border-s-2 border-line ps-5">
          {data.events.map((event, index) => <li key={`${event.type}:${event.occurredAt}:${index}`} className="relative">
            <span aria-hidden className="absolute -start-[30px] top-1.5 size-4 rounded-full border-2 border-brand bg-white" />
            <p className="font-semibold">{t(`customerTracking.event.${event.type}`)}</p>
            <time className="text-xs text-slate-500" dateTime={event.occurredAt}>{dateTime(event.occurredAt)}</time>
            {event.city && <p className="mt-1 text-sm text-slate-600"><bdi>{event.city}</bdi></p>}
          </li>)}
        </ol>}
      </Card>
      {data.parcels && <Card>
        <h2 className="mb-3 font-bold">{t('customerTracking.parcels')}</h2>
        <ul className="space-y-2">{data.parcels.map(parcel => <li className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-slate-50 p-3" key={parcel.barcode}><span className="break-all font-mono text-sm" dir="ltr">{parcel.barcode}</span><StatusBadge domain="shipment" value={parcel.status} /></li>)}</ul>
      </Card>}
      {data.deliveryProof && <Card><div className="flex items-center gap-3"><CheckCircle2 className="size-6 shrink-0 text-green-600" aria-hidden /><div><h2 className="font-bold">{t('customerTracking.proof')}</h2><p className="text-sm text-slate-600">{t(`customerTracking.method.${data.deliveryProof.method}`)} · {dateTime(data.deliveryProof.deliveredAt)}</p></div></div></Card>}
  </>
}
