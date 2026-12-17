import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { CalendarCheck, Zap } from 'lucide-react'
import { Modal } from '@/components/ui/Modal'
import { Button } from '@/components/ui/Button'
import { Badge } from '@/components/ui/Badge'
import { Field } from '@/components/ui/Field'
import { FormError } from '@/components/ui/FormError'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { cn } from '@/lib/cn'
import { formatMoney } from '@/lib/format'
import { PriceBreakdown } from '@/features/offers/PriceBreakdown'
import { CHOSEN_CARRIER_KEY, readChosenCarrier } from '@/features/catalog/api'
import { useBook, useOffersForRequest } from './api'

/** Modes de remise proposés par une offre (le dépôt en agence est toujours possible). */
const pickupModes = (o) => [o.homePickup && 'HOME_PICKUP', 'AGENCY_DROPOFF', o.relayDropoff && 'RELAY_DROPOFF'].filter(Boolean)

/** Offre présélectionnée : celle choisie sur la marketplace (bouton « Choisir »), sinon la moins chère. */
function initialOffer(estimates) {
  const chosen = readChosenCarrier()
  const available = estimates.filter((e) => e.price)
  return (chosen && (available.find((e) => e.offerId === chosen.offerId) ?? available.find((e) => e.carrierId === chosen.carrierId))) ?? available[0] ?? null
}

/**
 * Réservation d'une ou plusieurs demandes d'expédition READY (spec 03 US-B2B-04 CA3, spec 02 US-CLI-07) :
 * comparaison des offres chiffrées (prix TTC détaillé, délai, acceptation immédiate ou non), puis choix du mode de
 * remise, du créneau de collecte et du règlement. Une réservation est créée par demande ; le prix est garanti
 * (devis accepté) et la demande passe à BOOKED. Montée seulement quand elle est ouverte.
 */
export function BookModal({ requests, onClose }) {
  return requests?.length ? <BookModalBody requests={requests} onClose={onClose} /> : null
}

function BookModalBody({ requests, onClose }) {
  const { t } = useTranslation()
  const first = requests[0]
  const estimates = useOffersForRequest(first.id)
  const [result, setResult] = useState(null)
  const book = useBook((list) => {
    sessionStorage.removeItem(CHOSEN_CARRIER_KEY)
    setResult(list)
  })

  return (
    <Modal open onClose={onClose} width="max-w-3xl" title={t('pro.book.title', { count: requests.length, ref: first.orderReference })}>
      {result ? (
        <BookResult bookings={result} onClose={onClose} />
      ) : estimates.isPending ? (
        <div className="space-y-3">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-20 w-full rounded-xl" />)}</div>
      ) : estimates.isError ? (
        <ErrorState error={estimates.error} onRetry={estimates.refetch} />
      ) : (
        <BookForm requests={requests} estimates={estimates.data} book={book} onClose={onClose} />
      )}
    </Modal>
  )
}

function BookForm({ requests, estimates, book, onClose }) {
  const { t } = useTranslation()
  const [offer, setOffer] = useState(() => initialOffer(estimates))
  const [pickupMode, setPickupMode] = useState(() => (offer ? pickupModes(offer)[0] : 'AGENCY_DROPOFF'))
  const [slot, setSlot] = useState({ date: '', from: '09:00', to: '12:00' })
  const [paymentMode, setPaymentMode] = useState('ON_ACCOUNT')
  const [insured, setInsured] = useState(false)
  const [instructions, setInstructions] = useState('')
  const [expanded, setExpanded] = useState(null)

  const choose = (e) => {
    setOffer(e)
    if (!pickupModes(e).includes(pickupMode)) setPickupMode(pickupModes(e)[0])
  }
  const submit = (ev) => {
    ev.preventDefault()
    if (!offer) return
    const at = (time) => new Date(`${slot.date}T${time}:00`).toISOString()
    book.mutate({
      requestIds: requests.map((r) => r.id), offerId: offer.offerId, pickupMode, paymentMode, insured, instructions: instructions.trim() || null,
      pickupSlotStart: pickupMode === 'HOME_PICKUP' && slot.date ? at(slot.from) : null,
      pickupSlotEnd: pickupMode === 'HOME_PICKUP' && slot.date ? at(slot.to) : null,
    })
  }

  return (
    <form onSubmit={submit} className="space-y-5">
      {requests.length > 1 && <p className="rounded-lg bg-blue-50 px-3 py-2 text-xs text-blue-800">{t('pro.book.manyHint', { count: requests.length, ref: requests[0].orderReference })}</p>}
      <fieldset>
        <legend className="label">{t('pro.book.offers')}</legend>
        {estimates.length === 0 && <p className="text-[13px] text-slate-500">{t('pro.book.noOffer')}</p>}
        <ul className="space-y-2">
          {estimates.map((e) => (
            <li key={e.offerId}>
              <label className={cn('flex cursor-pointer gap-3 rounded-xl border p-3 transition-colors',
                !e.price && 'cursor-not-allowed opacity-60', offer?.offerId === e.offerId ? 'border-brand bg-orange-50/40' : 'border-line hover:border-slate-300')}>
                <input type="radio" name="offer" className="mt-1" disabled={!e.price} checked={offer?.offerId === e.offerId} onChange={() => choose(e)} />
                <div className="min-w-0 flex-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <p className="font-semibold">{e.carrierName}</p>
                    <span className="text-[13px] text-slate-500">{e.offerName}</span>
                    {e.autoAccept && <Badge tone="green" dot={false}><Zap className="size-3" aria-hidden />{t('pro.book.instant')}</Badge>}
                  </div>
                  <p className="text-xs text-slate-500">
                    {t(`catalog.serviceType.${e.serviceType}`)} · {e.estimatedDaysMax != null ? t('catalog.daysRange', { min: e.estimatedDaysMin ?? 0, max: e.estimatedDaysMax }) : '—'}
                  </p>
                  {!e.price && <p className="mt-1 text-xs font-medium text-red-600">{t(`pro.book.reason.${e.unavailableReason}`, { defaultValue: e.unavailableReason })}</p>}
                  {e.price && expanded === e.offerId && <div className="mt-3 max-w-sm"><PriceBreakdown price={e.price} /></div>}
                </div>
                {e.price && (
                  <div className="text-end">
                    <p className="text-[15px] font-bold tabular-nums" dir="ltr">{formatMoney(e.price.total, e.price.currency)}</p>
                    <button type="button" className="text-xs font-semibold text-brand" onClick={(ev) => { ev.preventDefault(); setExpanded(expanded === e.offerId ? null : e.offerId) }}>
                      {t(expanded === e.offerId ? 'pro.book.hideDetail' : 'pro.book.showDetail')}
                    </button>
                  </div>
                )}
              </label>
            </li>
          ))}
        </ul>
      </fieldset>

      {offer && (
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label={t('pro.book.pickupMode')}>
            <select className="input" value={pickupMode} onChange={(e) => setPickupMode(e.target.value)}>
              {pickupModes(offer).map((m) => <option key={m} value={m}>{t(`bookings.pickup.${m}`)}</option>)}
            </select>
          </Field>
          <Field label={t('pro.book.payment')} hint={t(`pro.book.paymentHint.${paymentMode}`)}>
            <select className="input" value={paymentMode} onChange={(e) => setPaymentMode(e.target.value)}>
              {['ON_ACCOUNT', 'ONLINE'].map((m) => <option key={m} value={m}>{t(`pro.book.paymentMode.${m}`)}</option>)}
            </select>
          </Field>
          {pickupMode === 'HOME_PICKUP' && (
            <div className="grid grid-cols-3 gap-2 sm:col-span-2">
              <Field label={t('pro.book.slotDate')} hint={t('pro.book.slotHint')}>
                <input className="input" type="date" value={slot.date} onChange={(e) => setSlot((s) => ({ ...s, date: e.target.value }))} />
              </Field>
              <Field label={t('pro.book.slotFrom')}><input className="input" type="time" value={slot.from} onChange={(e) => setSlot((s) => ({ ...s, from: e.target.value }))} /></Field>
              <Field label={t('pro.book.slotTo')}><input className="input" type="time" value={slot.to} onChange={(e) => setSlot((s) => ({ ...s, to: e.target.value }))} /></Field>
            </div>
          )}
          <Field label={t('pro.book.instructions')} className="sm:col-span-2">
            <textarea className="input min-h-16" maxLength={500} value={instructions} onChange={(e) => setInstructions(e.target.value)} />
          </Field>
          <label className="flex items-center gap-2 text-[13px] sm:col-span-2">
            <input type="checkbox" checked={insured} onChange={(e) => setInsured(e.target.checked)} />{t('pro.book.insured')}
          </label>
        </div>
      )}
      <FormError error={book.error} />
      <div className="-mx-6 -mb-5 flex items-center justify-end gap-2 border-t border-line px-6 py-4">
        {offer && <p className="me-auto text-xs text-slate-500">{t(offer.autoAccept ? 'pro.book.autoHint' : 'pro.book.manualHint')}</p>}
        <Button variant="outline" onClick={onClose}>{t('common.cancel')}</Button>
        <Button type="submit" loading={book.isPending} disabled={!offer}><CalendarCheck className="size-4" aria-hidden />{t('pro.book.confirm', { count: requests.length })}</Button>
      </div>
    </form>
  )
}

function BookResult({ bookings, onClose }) {
  const { t } = useTranslation()
  return (
    <div className="space-y-4">
      <p className="text-[14px] font-semibold">{t('pro.book.done', { count: bookings.length })}</p>
      <ul className="divide-y divide-line rounded-xl border border-line">
        {bookings.map((b) => (
          <li key={b.id} className="flex flex-wrap items-center gap-3 px-4 py-2.5 text-[13px]">
            <span className="font-mono font-semibold" dir="ltr">{b.reference}</span>
            <span className="text-slate-500">{b.orderReference} → <bdi>{b.destinationCity}</bdi></span>
            <span className="ms-auto tabular-nums" dir="ltr">{formatMoney(b.totalAmount, b.currency)}</span>
            <StatusBadge domain="booking" value={b.status} />
            {b.trackingNumber && <span className="font-mono text-xs text-emerald-700" dir="ltr">{b.trackingNumber}</span>}
          </li>
        ))}
      </ul>
      <div className="flex justify-end"><Button onClick={onClose}>{t('common.close')}</Button></div>
    </div>
  )
}
