import { Link, useLocation, useParams } from 'react-router'
import { useTranslation } from 'react-i18next'
import {
  ArrowLeft, Banknote, CheckCircle2, Clock, FileText, House, Info, Mail, MapPin, MapPinOff, Phone, Store, Truck, Weight,
} from 'lucide-react'
import { Button } from '@/components/ui/Button'
import { Badge } from '@/components/ui/Badge'
import { Card } from '@/components/ui/Card'
import { EmptyState, ErrorState, Skeleton } from '@/components/ui/States'
import { formatDate, formatNumber } from '@/lib/format'
import { useCatalogCarrier, useChooseCarrier } from './api'
import { CarrierLogo, Delay, Rating } from './components'

const DAYS = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY']
const hhmm = (v) => String(v ?? '').slice(0, 5)

/**
 * Fiche publique d'une entreprise de livraison (spec 01 US-VIS-03) : présentation, contacts publics, offres
 * publiées, zones desservies, capacités de transport agrégées, horaires, conditions générales et avis approuvés.
 * Aucune donnée privée : ni véhicule individuel (spec 02 §2), ni employé, ni tarif interne.
 */
export default function CarrierPublicPage({ basePath = '/marketplace', embedded = false }) {
  const { t } = useTranslation()
  const { carrierId } = useParams()
  const location = useLocation()
  const carrier = useCatalogCarrier(carrierId)
  const choose = useChooseCarrier()
  const back = `${basePath}${location.search}`

  const wrap = (children) => (embedded ? children : <div className="mx-auto max-w-7xl px-5 py-8">{children}</div>)

  if (carrier.isPending) return wrap(<Skeleton className="h-96" />)
  if (carrier.isError) {
    return wrap(
      <div className="card">
        {carrier.error?.status === 404 ? (
          <EmptyState message={t('catalog.notFound')} action={<Link to={back}><Button variant="outline" size="sm">{t('catalog.backToList')}</Button></Link>} />
        ) : <ErrorState error={carrier.error} onRetry={carrier.refetch} />}
      </div>,
    )
  }
  const c = carrier.data
  const served = c.zones.filter((z) => !z.excluded)
  const excluded = c.zones.filter((z) => z.excluded)
  const hours = [...c.openingHours].sort((a, b) => DAYS.indexOf(a.day) - DAYS.indexOf(b.day))

  return wrap(
    <>
      <Link to={back} className="mb-4 inline-flex items-center gap-1.5 rounded-lg px-2 py-1 -ms-2 text-[13px] font-semibold text-slate-500 transition-colors hover:bg-white hover:text-ink">
        <ArrowLeft className="size-4 rtl:rotate-180" aria-hidden />{t('catalog.backToList')}
      </Link>

      <section className="card relative mb-5 flex flex-wrap items-center gap-5 overflow-hidden border-t-4 border-t-brand p-6">
        <CarrierLogo carrier={c} className="size-20 text-2xl" />
        <div className="min-w-0 flex-1">
          <h1 className="text-2xl font-extrabold tracking-tight">{c.displayName}</h1>
          <p className="text-xs text-slate-500">{c.legalName}</p>
          <div className="mt-2"><Rating value={c.ratingAvg} count={c.ratingCount} size="lg" /></div>
        </div>
        <div className="flex flex-col items-stretch gap-2 sm:items-end">
          <Button onClick={() => choose(c)}><CheckCircle2 className="size-4" aria-hidden />{t('catalog.choose.carrier')}</Button>
          <p className="max-w-64 text-[11.5px] text-slate-500">{t('catalog.choose.hint')}</p>
        </div>
      </section>

      <div className="grid gap-5 lg:grid-cols-[1fr_340px]">
        <div className="space-y-5">
          <Card title={t('catalog.about')}>
            <p className="whitespace-pre-line text-[13.5px] text-slate-700">{c.description || t('catalog.noDescription')}</p>
          </Card>

          <Card title={t('catalog.offers')}>
            {c.offers.length === 0 ? <EmptyState message={t('catalog.noOffers')} /> : (
              <ul className="grid gap-3 md:grid-cols-2">
                {c.offers.map((o) => (
                  <li key={o.id} className="flex flex-col gap-3 rounded-xl border border-line p-4">
                    <div className="flex items-start justify-between gap-2">
                      <p className="font-bold">{o.name}</p>
                      <Badge tone="orange" dot={false}>{t(`catalog.serviceType.${o.serviceType}`)}</Badge>
                    </div>
                    <ul className="space-y-1.5 text-[12.5px] text-slate-600">
                      <li className="flex items-center gap-2"><Clock className="size-3.5 text-brand" aria-hidden /><Delay min={o.estimatedDaysMin} max={o.estimatedDaysMax} /></li>
                      {(o.maxWeightKg != null || o.maxLengthCm != null) && (
                        <li className="flex items-center gap-2"><Weight className="size-3.5 text-brand" aria-hidden />
                          {[o.maxWeightKg != null && t('catalog.maxWeight', { value: formatNumber(o.maxWeightKg) }),
                            o.maxLengthCm != null && t('catalog.maxLength', { value: formatNumber(o.maxLengthCm) })].filter(Boolean).join(' · ')}
                        </li>
                      )}
                      <li className="flex flex-wrap gap-1.5 pt-1">
                        {o.homePickup && <Badge tone="blue" dot={false}><House className="size-3" aria-hidden />{t('catalog.homePickup')}</Badge>}
                        {o.relayDropoff && <Badge tone="violet" dot={false}><Store className="size-3" aria-hidden />{t('catalog.relayDropoff')}</Badge>}
                        {o.codAllowed && <Badge tone="green" dot={false}><Banknote className="size-3" aria-hidden />{t('catalog.cod')}</Badge>}
                        <Badge tone="gray" dot={false}>{t(`catalog.scope.${o.scope}`)}</Badge>
                      </li>
                    </ul>
                    <Button size="sm" variant="outline" className="mt-auto" onClick={() => choose(c, o)}>{t('catalog.choose.offer')}</Button>
                  </li>
                ))}
              </ul>
            )}
            <p className="mt-3 text-xs text-slate-500">{t('catalog.priceNote')}</p>
          </Card>

          <Card title={t('catalog.fleet.title')}>
            {c.fleet.operationalVehicles === 0 ? <EmptyState message={t('catalog.fleet.empty')} /> : (
              <>
                <ul className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
                  {c.fleet.categories.map((cat) => (
                    <li key={cat.type} className="rounded-xl bg-canvas p-4">
                      <Truck className="size-5 text-brand" aria-hidden />
                      <p className="mt-2 text-2xl font-extrabold"><bdi>{cat.count}</bdi></p>
                      <p className="text-[13px] font-semibold">{t(`status.vehicleType.${cat.type}`)}</p>
                      {cat.maxPayloadKg != null && <p className="text-xs text-slate-500">{t('catalog.fleet.upTo', { value: formatNumber(cat.maxPayloadKg) })}</p>}
                    </li>
                  ))}
                </ul>
                <dl className="mt-4 grid gap-3 text-[13px] sm:grid-cols-3">
                  <div><dt className="text-xs text-slate-500">{t('catalog.fleet.operational')}</dt><dd className="font-bold"><bdi>{c.fleet.operationalVehicles}</bdi></dd></div>
                  <div><dt className="text-xs text-slate-500">{t('catalog.fleet.maxPayload')}</dt><dd className="font-bold">{c.fleet.maxPayloadKg != null ? `${formatNumber(c.fleet.maxPayloadKg)} kg` : '—'}</dd></div>
                  <div><dt className="text-xs text-slate-500">{t('catalog.fleet.maxVolume')}</dt><dd className="font-bold">{c.fleet.maxVolumeM3 != null ? `${formatNumber(c.fleet.maxVolumeM3)} m³` : '—'}</dd></div>
                </dl>
                {c.fleet.equipment.length > 0 && (
                  <div className="mt-4 flex flex-wrap gap-1.5">
                    {c.fleet.equipment.map((e) => <Badge key={e} tone="blue" dot={false}>{t(`catalog.equipment.${e}`, { defaultValue: e })}</Badge>)}
                  </div>
                )}
              </>
            )}
            <p className="mt-4 flex items-start gap-2 text-xs text-slate-500"><Info className="size-3.5 shrink-0" aria-hidden />{t('catalog.fleet.privacy')}</p>
          </Card>

          <Card title={t('catalog.reviews', { count: c.ratingCount })}>
            {c.reviews.length === 0 ? <EmptyState message={t('catalog.noReviews')} /> : (
              <ul className="divide-y divide-line">
                {c.reviews.map((r, i) => (
                  <li key={`${r.createdAt}-${i}`} className="py-4 first:pt-0">
                    <div className="flex items-center justify-between gap-3">
                      <Rating value={r.rating} />
                      <span className="text-xs text-slate-500">{formatDate(r.createdAt)}</span>
                    </div>
                    {r.comment && <p className="mt-2 text-[13.5px] text-slate-700">{r.comment}</p>}
                    {r.carrierReply && (
                      <p className="mt-2 rounded-lg border-s-2 border-brand bg-canvas px-3 py-2 text-[12.5px] text-slate-600">
                        <b>{t('catalog.carrierReply', { name: c.displayName })}</b> {r.carrierReply}
                      </p>
                    )}
                  </li>
                ))}
              </ul>
            )}
            <p className="mt-3 text-xs text-slate-500">{t('catalog.verifiedReviews')}</p>
          </Card>
        </div>

        <div className="space-y-5">
          <Card title={t('catalog.contact')}>
            <ul className="space-y-2 text-[13px]">
              {c.publicPhone && <li className="flex items-center gap-2"><Phone className="size-4 text-brand" aria-hidden /><a href={`tel:${c.publicPhone}`} dir="ltr" className="hover:underline">{c.publicPhone}</a></li>}
              {c.publicEmail && <li className="flex items-center gap-2"><Mail className="size-4 text-brand" aria-hidden /><a href={`mailto:${c.publicEmail}`} dir="ltr" className="hover:underline">{c.publicEmail}</a></li>}
              {!c.publicPhone && !c.publicEmail && <li className="text-slate-500">—</li>}
            </ul>
          </Card>

          <Card title={t('catalog.zones')}>
            {served.length === 0 ? <p className="text-[13px] text-slate-500">—</p> : (
              <ul className="space-y-1.5 text-[13px]">
                {served.map((z, i) => (
                  <li key={`${z.name}-${i}`} className="flex items-start gap-2"><MapPin className="mt-0.5 size-4 shrink-0 text-brand" aria-hidden />
                    <span><b>{z.name}</b><span className="block text-xs text-slate-500">{[z.city, z.region, z.countryCode].filter(Boolean).join(' · ')}</span></span>
                  </li>
                ))}
              </ul>
            )}
            {excluded.length > 0 && (
              <>
                <p className="label mt-4">{t('catalog.excludedZones')}</p>
                <ul className="space-y-1.5 text-[13px]">
                  {excluded.map((z, i) => (
                    <li key={`${z.name}-${i}`} className="flex items-center gap-2 text-slate-500"><MapPinOff className="size-4 shrink-0 text-red-500" aria-hidden />{z.city || z.region || z.name}</li>
                  ))}
                </ul>
              </>
            )}
          </Card>

          <Card title={t('catalog.openingHours')}>
            {hours.length === 0 ? <p className="text-[13px] text-slate-500">{t('catalog.noHours')}</p> : (
              <ul className="space-y-1 text-[13px]">
                {hours.map((h, i) => (
                  <li key={`${h.day}-${i}`} className="flex justify-between gap-3"><span>{t(`days.${h.day}`)}</span><span dir="ltr" className="font-semibold">{hhmm(h.opens)} – {hhmm(h.closes)}</span></li>
                ))}
              </ul>
            )}
          </Card>

          <Card title={<><FileText className="size-4 text-brand" aria-hidden />{t('catalog.terms')}</>}>
            <p className="max-h-60 overflow-y-auto whitespace-pre-line text-[12.5px] text-slate-600">{c.terms || t('catalog.noTerms')}</p>
          </Card>
        </div>
      </div>
    </>,
  )
}
