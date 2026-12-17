import { Link } from 'react-router'
import { useTranslation } from 'react-i18next'
import { Banknote, Clock, House, MapPin, Star, Store, Truck } from 'lucide-react'
import { Badge } from '@/components/ui/Badge'
import { cn } from '@/lib/cn'
import { formatNumber, initials } from '@/lib/format'

/** Note en étoiles (lecture seule), avec le nombre d'avis si `count` est fourni (moyenne d'un transporteur). */
export function Rating({ value, count, size = 'sm' }) {
  const { t } = useTranslation()
  const full = Math.round(Number(value ?? 0))
  if (value == null) return <span className="text-xs text-slate-500">{t('catalog.noRating')}</span>
  return (
    <span className="inline-flex items-center gap-1.5" aria-label={t('catalog.ratingLabel', { value: formatNumber(value, { maximumFractionDigits: 1 }), count: count ?? 1 })}>
      <span className="flex" aria-hidden>
        {[1, 2, 3, 4, 5].map((i) => (
          <Star key={i} className={cn(size === 'lg' ? 'size-5' : 'size-3.5', i <= full ? 'fill-amber-400 text-amber-400' : 'text-slate-300')} />
        ))}
      </span>
      <b className={size === 'lg' ? 'text-lg' : 'text-[13px]'}><bdi>{formatNumber(value, { maximumFractionDigits: 1 })}</bdi></b>
      {count != null && <span className="text-xs text-slate-500">({t('catalog.reviewsCount', { count })})</span>}
    </span>
  )
}

/** Logo du transporteur, ou ses initiales sur fond de marque. */
export function CarrierLogo({ carrier, className }) {
  if (carrier.logoUrl) {
    return <img src={carrier.logoUrl} alt="" className={cn('size-14 shrink-0 rounded-xl border border-line object-contain bg-white', className)} />
  }
  return (
    <span className={cn('grid size-14 shrink-0 place-items-center rounded-xl bg-gradient-to-br from-navy-3 to-navy text-lg font-extrabold text-white shadow-[0_8px_18px_-10px_rgba(11,31,58,.8)]', className)} aria-hidden>
      {initials(carrier.displayName)}
    </span>
  )
}

/** Délai annoncé « 1 à 3 jours » (ou « jour même »). */
export function Delay({ min, max }) {
  const { t } = useTranslation()
  if (min == null && max == null) return null
  if (max === 0) return t('catalog.sameDay')
  if (min === 0 && max != null) return t('catalog.sameDayTo', { count: max })
  if (min === max || max == null) return t('common.days', { count: min })
  return t('catalog.daysRange', { min, max })
}

/** Carte d'un transporteur dans la liste (US-VIS-02 CA2). */
export function CarrierCard({ carrier, to }) {
  const { t } = useTranslation()
  return (
    <li className="card card-hover group flex flex-col gap-4">
      <div className="flex items-start gap-4">
        <CarrierLogo carrier={carrier} />
        <div className="min-w-0 flex-1">
          <h3 className="truncate text-base font-bold"><Link to={to} className="transition-colors group-hover:text-brand">{carrier.displayName}</Link></h3>
          <Rating value={carrier.ratingAvg} count={carrier.ratingCount} />
          {carrier.summary && <p className="mt-2 line-clamp-2 text-[13px] text-slate-600">{carrier.summary}</p>}
        </div>
      </div>
      <div className="flex flex-wrap gap-1.5">
        {carrier.serviceTypes.map((s) => <Badge key={s} tone="orange" dot={false}>{t(`catalog.serviceType.${s}`)}</Badge>)}
        {carrier.homePickup && <Badge tone="blue" dot={false}><House className="size-3" aria-hidden />{t('catalog.homePickup')}</Badge>}
        {carrier.relayDropoff && <Badge tone="violet" dot={false}><Store className="size-3" aria-hidden />{t('catalog.relayDropoff')}</Badge>}
        {carrier.cod && <Badge tone="green" dot={false}><Banknote className="size-3" aria-hidden />{t('catalog.cod')}</Badge>}
      </div>
      <dl className="grid gap-2 text-[12.5px] text-slate-600 sm:grid-cols-3">
        <div className="flex items-center gap-1.5"><MapPin className="size-3.5 shrink-0 text-brand" aria-hidden />
          <dt className="sr-only">{t('catalog.cities')}</dt><dd className="truncate">{carrier.cities.join(', ') || '—'}</dd></div>
        <div className="flex items-center gap-1.5"><Clock className="size-3.5 shrink-0 text-brand" aria-hidden />
          <dt className="sr-only">{t('catalog.delay')}</dt><dd><Delay min={carrier.minDays} max={carrier.maxDays} /></dd></div>
        <div className="flex items-center gap-1.5"><Truck className="size-3.5 shrink-0 text-brand" aria-hidden />
          <dt className="sr-only">{t('catalog.vehicleTypes')}</dt>
          <dd className="truncate">{carrier.vehicleTypes.map((v) => t(`status.vehicleType.${v}`)).join(', ') || '—'}</dd></div>
      </dl>
      <div className="mt-auto flex items-center justify-between gap-3 border-t border-line pt-3">
        <span className="text-xs text-slate-500">{t('catalog.offersCount', { count: carrier.offerCount })}</span>
        <Link to={to} className="inline-flex items-center gap-1 rounded-lg px-2 py-1 text-[13px] font-semibold text-brand transition-colors hover:bg-brand-soft">{t('catalog.viewProfile')}</Link>
      </div>
    </li>
  )
}
