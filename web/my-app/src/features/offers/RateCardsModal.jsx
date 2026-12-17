import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Calculator, Plus } from 'lucide-react'
import { Modal } from '@/components/ui/Modal'
import { Button } from '@/components/ui/Button'
import { Table } from '@/components/ui/Table'
import { Field } from '@/components/ui/Field'
import { FormError } from '@/components/ui/FormError'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { FilterTabs } from '@/components/ui/Toolbar'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { formatDate, formatMoney, formatNumber } from '@/lib/format'
import { useToday } from '@/lib/useToday'
import { useZones } from '@/features/marketplace/api'
import { useCloseRateCard, useCreateRateCard, useDeleteRateCard, useRateCards, useSimulate } from './api'
import { PriceBreakdown } from './PriceBreakdown'

const num = (v) => (v === '' || v == null ? null : Number(v))

/**
 * Grilles tarifaires d'une offre (US-COM-04 / 06) et simulateur de devis (CA4).
 * Une nouvelle grille de la même tranche à une date future termine l'actuelle la veille (hausse annoncée) ;
 * une grille en vigueur se termine mais ne se supprime pas (devis déjà émis).
 */
export function RateCardsModal({ tenantId, offer, onClose }) {
  const { t } = useTranslation()
  const [tab, setTab] = useState('cards')
  return (
    <Modal open={!!offer} onClose={() => { setTab('cards'); onClose() }} width="max-w-4xl" title={offer ? t('offers.cards.title', { name: offer.name }) : ''}>
      {offer && (
        <>
          <FilterTabs
            className="mb-4"
            value={tab}
            onChange={setTab}
            options={[{ value: 'cards', label: t('offers.cards.tab') }, { value: 'simulate', label: t('offers.sim.tab') }]}
          />
          {tab === 'cards' ? <Cards tenantId={tenantId} offer={offer} /> : <Simulator tenantId={tenantId} offer={offer} />}
        </>
      )}
    </Modal>
  )
}

function Cards({ tenantId, offer }) {
  const { t } = useTranslation()
  const cards = useRateCards(tenantId, offer.id)
  const zones = useZones(tenantId)
  const close = useCloseRateCard(tenantId, offer.id)
  const remove = useDeleteRateCard(tenantId, offer.id)
  const [adding, setAdding] = useState(false)
  const zoneName = (id) => (id ? zones.data?.find((z) => z.id === id)?.name ?? '…' : t('offers.cards.anyZone'))

  if (cards.isPending) return <TableSkeleton rows={3} />
  if (cards.isError) return <ErrorState error={cards.error} onRetry={cards.refetch} />
  return (
    <div className="space-y-4">
      {cards.data.length === 0 ? (
        <EmptyState message={t('offers.cards.empty')} />
      ) : (
        <Table
          minWidth={820}
          columns={[
            { label: t('offers.cards.route') },
            { label: t('offers.cards.weight') },
            { label: t('offers.cards.price') },
            { label: t('offers.cards.validity') },
            { label: t('common.status') },
            { label: t('common.actions'), end: true },
          ]}
        >
          {cards.data.map((c) => (
            <tr key={c.id}>
              <td className="text-[12.5px]"><bdi>{zoneName(c.originZoneId)}</bdi> → <bdi>{zoneName(c.destinationZoneId)}</bdi></td>
              <td className="tabular-nums" dir="ltr">{formatNumber(c.weightFromKg)} – {c.weightToKg != null ? formatNumber(c.weightToKg) : '∞'} kg</td>
              <td className="text-[12.5px]">
                <p>{t('offers.cards.formula', { base: formatMoney(c.basePrice, c.currency), perKg: formatMoney(c.pricePerKg, c.currency) })}</p>
                {c.minimumPrice != null && <p className="text-slate-500">{t('offers.cards.minimum', { value: formatMoney(c.minimumPrice, c.currency) })}</p>}
              </td>
              <td className="text-[12.5px] text-slate-600">{formatDate(c.validFrom)} → {c.validTo ? formatDate(c.validTo) : t('offers.cards.noEnd')}</td>
              <td><StatusBadge domain="rateCard" value={c.state} /></td>
              <td className="text-end">
                {c.state === 'SCHEDULED' && (
                  <Button size="sm" variant="ghost" loading={remove.isPending && remove.variables?.id === c.id} onClick={() => remove.mutate(c)}>{t('common.delete')}</Button>
                )}
                {c.state === 'ACTIVE' && !c.validTo && (
                  <Button size="sm" variant="ghost" loading={close.isPending && close.variables?.card.id === c.id} onClick={() => close.mutate({ card: c })}>{t('offers.cards.close')}</Button>
                )}
              </td>
            </tr>
          ))}
        </Table>
      )}
      {adding ? (
        <CardForm tenantId={tenantId} offer={offer} zones={(zones.data ?? []).filter((z) => !z.excluded)} onDone={() => setAdding(false)} />
      ) : (
        <Button variant="outline" onClick={() => setAdding(true)}><Plus className="size-4" aria-hidden />{t('offers.cards.add')}</Button>
      )}
    </div>
  )
}

function CardForm({ tenantId, offer, zones, onDone }) {
  const { t } = useTranslation()
  const today = useToday()
  const [f, setF] = useState({
    originZoneId: '', destinationZoneId: '', weightFromKg: '0', weightToKg: '', basePrice: '', pricePerKg: '', minimumPrice: '', volumetricDivisor: '5000',
    fuelPercent: '', remoteAreaAmount: '', fragileAmount: '', saturdayAmount: '', insurancePercent: '', validFrom: today, validTo: '',
  })
  const create = useCreateRateCard(tenantId, offer.id, onDone)
  const set = (k) => (e) => setF((x) => ({ ...x, [k]: e.target.value }))
  const errors = create.error?.errors ?? {}
  const submit = (e) => {
    e.preventDefault()
    create.mutate({
      originZoneId: f.originZoneId || null, destinationZoneId: f.destinationZoneId || null, weightFromKg: num(f.weightFromKg), weightToKg: num(f.weightToKg),
      currency: offer.currency, basePrice: num(f.basePrice) ?? 0, pricePerKg: num(f.pricePerKg) ?? 0, minimumPrice: num(f.minimumPrice),
      volumetricDivisor: num(f.volumetricDivisor),
      surcharges: { fuelPercent: num(f.fuelPercent), remoteAreaAmount: num(f.remoteAreaAmount), fragileAmount: num(f.fragileAmount),
        saturdayAmount: num(f.saturdayAmount), insurancePercent: num(f.insurancePercent) },
      validFrom: f.validFrom, validTo: f.validTo || null,
    })
  }
  const input = (k, props = {}) => <input className="input" type="number" min="0" step="any" value={f[k]} onChange={set(k)} {...props} />
  const zoneSelect = (k) => (
    <select className="input" value={f[k]} onChange={set(k)}>
      <option value="">{t('offers.cards.anyZone')}</option>
      {zones.map((z) => <option key={z.id} value={z.id}>{z.name}</option>)}
    </select>
  )

  return (
    <form onSubmit={submit} className="grid gap-3 rounded-xl border border-line bg-slate-50/60 p-4 sm:grid-cols-4">
      <p className="text-[13px] font-bold sm:col-span-4">{t('offers.cards.add')}</p>
      <Field label={t('offers.cards.origin')} className="sm:col-span-2">{zoneSelect('originZoneId')}</Field>
      <Field label={t('offers.cards.destination')} className="sm:col-span-2">{zoneSelect('destinationZoneId')}</Field>
      <Field label={t('offers.cards.weightFrom')} error={errors.weightFromKg}>{input('weightFromKg', { required: true })}</Field>
      <Field label={t('offers.cards.weightTo')} hint={t('offers.cards.weightToHint')}>{input('weightToKg')}</Field>
      <Field label={t('offers.cards.basePrice')} error={errors.basePrice}>{input('basePrice', { required: true })}</Field>
      <Field label={t('offers.cards.pricePerKg')} error={errors.pricePerKg}>{input('pricePerKg', { required: true })}</Field>
      <Field label={t('offers.cards.minimumPrice')}>{input('minimumPrice')}</Field>
      <Field label={t('offers.cards.divisor')} hint={t('offers.cards.divisorHint')}>{input('volumetricDivisor', { min: 1000, max: 10000 })}</Field>
      <Field label={t('offers.cards.fuel')}>{input('fuelPercent', { max: 100 })}</Field>
      <Field label={t('offers.cards.insurance')}>{input('insurancePercent', { max: 100 })}</Field>
      <Field label={t('offers.cards.remote')}>{input('remoteAreaAmount')}</Field>
      <Field label={t('offers.cards.fragile')}>{input('fragileAmount')}</Field>
      <Field label={t('offers.cards.saturday')}>{input('saturdayAmount')}</Field>
      <div />
      <Field label={t('offers.cards.validFrom')} error={errors.validFrom} className="sm:col-span-2">
        <input className="input" type="date" required min={today} value={f.validFrom} onChange={set('validFrom')} />
      </Field>
      <Field label={t('offers.cards.validTo')} className="sm:col-span-2">
        <input className="input" type="date" min={f.validFrom} value={f.validTo} onChange={set('validTo')} />
      </Field>
      <p className="text-xs text-slate-500 sm:col-span-4">{t('offers.cards.futureHint')}</p>
      <div className="sm:col-span-4"><FormError error={create.error} /></div>
      <div className="flex justify-end gap-2 sm:col-span-4">
        <Button variant="outline" onClick={onDone}>{t('common.cancel')}</Button>
        <Button type="submit" loading={create.isPending}>{t('common.save')}</Button>
      </div>
    </form>
  )
}

function Simulator({ tenantId, offer }) {
  const { t } = useTranslation()
  const [f, setF] = useState({ origin: 'Casablanca', destination: 'Rabat', weightKg: '2', lengthCm: '', widthCm: '', heightCm: '', fragile: false,
    declaredValue: '', insured: false, pickupDate: '' })
  const simulate = useSimulate(tenantId, offer.id)
  const set = (k) => (e) => setF((x) => ({ ...x, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value }))
  const submit = (e) => {
    e.preventDefault()
    const place = (city) => ({ city, countryCode: 'MA' })
    simulate.mutate({
      origin: place(f.origin), destination: place(f.destination), weightKg: num(f.weightKg), lengthCm: num(f.lengthCm), widthCm: num(f.widthCm),
      heightCm: num(f.heightCm), fragile: f.fragile, declaredValue: num(f.declaredValue), insured: f.insured, pickupDate: f.pickupDate || null,
    })
  }
  return (
    <div className="grid gap-6 md:grid-cols-[1fr_18rem]">
      <form onSubmit={submit} className="grid gap-3 sm:grid-cols-3">
        <Field label={t('offers.sim.origin')} className="sm:col-span-1"><input className="input" required value={f.origin} onChange={set('origin')} /></Field>
        <Field label={t('offers.sim.destination')} className="sm:col-span-1"><input className="input" required value={f.destination} onChange={set('destination')} /></Field>
        <Field label={t('offers.sim.weight')}><input className="input" type="number" min="0.001" step="any" required value={f.weightKg} onChange={set('weightKg')} /></Field>
        <Field label={t('offers.sim.length')}><input className="input" type="number" min="0" step="any" value={f.lengthCm} onChange={set('lengthCm')} /></Field>
        <Field label={t('offers.sim.width')}><input className="input" type="number" min="0" step="any" value={f.widthCm} onChange={set('widthCm')} /></Field>
        <Field label={t('offers.sim.height')}><input className="input" type="number" min="0" step="any" value={f.heightCm} onChange={set('heightCm')} /></Field>
        <Field label={t('offers.sim.declaredValue')}><input className="input" type="number" min="0" step="any" value={f.declaredValue} onChange={set('declaredValue')} /></Field>
        <Field label={t('offers.sim.pickupDate')}><input className="input" type="date" value={f.pickupDate} onChange={set('pickupDate')} /></Field>
        <div className="flex flex-col justify-end gap-2 pb-1 text-[13px]">
          <label className="flex items-center gap-2"><input type="checkbox" checked={f.fragile} onChange={set('fragile')} />{t('offers.sim.fragile')}</label>
          <label className="flex items-center gap-2"><input type="checkbox" checked={f.insured} onChange={set('insured')} />{t('offers.sim.insured')}</label>
        </div>
        <div className="sm:col-span-3"><Button type="submit" loading={simulate.isPending}><Calculator className="size-4" aria-hidden />{t('offers.sim.run')}</Button></div>
      </form>
      <div className="rounded-xl border border-line p-4">
        {simulate.data ? <PriceBreakdown price={simulate.data} /> : simulate.error ? <FormError error={simulate.error} /> : (
          <p className="text-[13px] text-slate-500">{t('offers.sim.hint')}</p>
        )}
      </div>
    </div>
  )
}
