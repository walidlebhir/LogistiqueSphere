import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Calculator, Pause, Pencil, Play, Plus, Send, Table2 } from 'lucide-react'
import { PageHeader } from '@/components/ui/PageHeader'
import { Button } from '@/components/ui/Button'
import { Card } from '@/components/ui/Card'
import { Table } from '@/components/ui/Table'
import { Badge } from '@/components/ui/Badge'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { Modal } from '@/components/ui/Modal'
import { Field } from '@/components/ui/Field'
import { FormError } from '@/components/ui/FormError'
import { ConfirmModal } from '@/components/ui/ConfirmModal'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { formatNumber } from '@/lib/format'
import { useTenant } from '@/lib/useTenant'
import { ACCEPTANCE_MODES, SCOPES, SERVICE_TYPES, TRANSPORT_MODES, useOfferTransition, useOffers, useSaveOffer } from './api'
import { RateCardsModal } from './RateCardsModal'

/**
 * Offres et tarifs du transporteur (spec 05, US-COM-03 / 04 / 06) : création d'une offre (limites, options, COD,
 * mode d'acceptation et délai de réponse), grilles tarifaires et simulateur, soumission à la validation LogiFlow,
 * suspension et remise en ligne. Une modification ne vaut que pour les nouveaux devis (US-COM-03 CA2).
 */
export default function OffersPage() {
  const { t } = useTranslation()
  const { tenantId } = useTenant()
  const offers = useOffers(tenantId)
  const [editing, setEditing] = useState(null)
  const [pricing, setPricing] = useState(null)
  const [confirm, setConfirm] = useState(null)
  const transition = useOfferTransition(tenantId)
  const run = () => transition.mutate(confirm, { onSuccess: () => setConfirm(null) })

  return (
    <>
      <PageHeader
        title={t('offers.title')}
        subtitle={t('offers.subtitle')}
        actions={<Button onClick={() => setEditing({})}><Plus className="size-4" aria-hidden />{t('offers.add')}</Button>}
      />
      <Card>
        {offers.isPending ? (
          <TableSkeleton />
        ) : offers.isError ? (
          <ErrorState error={offers.error} onRetry={offers.refetch} />
        ) : offers.data.length === 0 ? (
          <EmptyState message={t('offers.empty')} action={<Button onClick={() => setEditing({})}>{t('offers.add')}</Button>} />
        ) : (
          <Table
            minWidth={960}
            columns={[
              { label: t('offers.colOffer') },
              { label: t('offers.colLimits') },
              { label: t('offers.colDelay') },
              { label: t('offers.colAcceptance') },
              { label: t('common.status') },
              { label: t('common.actions'), end: true },
            ]}
          >
            {offers.data.map((o) => (
              <tr key={o.id}>
                <td>
                  <p className="font-semibold">{o.name}</p>
                  <p className="text-xs text-slate-500">{t(`catalog.serviceType.${o.serviceType}`)} · {t(`catalog.scope.${o.scope}`)}</p>
                </td>
                <td className="text-[12.5px] text-slate-600">
                  <p>{o.maxWeightKg ? t('catalog.maxWeight', { value: formatNumber(o.maxWeightKg) }) : t('offers.noLimit')}</p>
                  <div className="mt-1 flex flex-wrap gap-1">
                    {o.homePickup && <Badge dot={false}>{t('catalog.homePickup')}</Badge>}
                    {o.relayDropoff && <Badge dot={false}>{t('catalog.relayDropoff')}</Badge>}
                    {o.codAllowed && <Badge dot={false} tone="amber">{t('catalog.cod')}</Badge>}
                  </div>
                </td>
                <td className="text-slate-600">{o.estimatedDaysMax != null ? t('catalog.daysRange', { min: o.estimatedDaysMin ?? 0, max: o.estimatedDaysMax }) : '—'}</td>
                <td className="text-[12.5px]">
                  <p className="font-semibold">{t(`offers.acceptance.${o.acceptanceMode}`)}</p>
                  {o.acceptanceMode === 'MANUAL' && <p className="text-slate-500">{t('offers.slaHours', { count: o.responseSlaHours })}</p>}
                </td>
                <td>
                  <StatusBadge domain="offer" value={o.status} />
                  {o.rejectionReason && <p className="mt-1 max-w-48 text-xs text-red-600">{o.rejectionReason}</p>}
                </td>
                <td className="text-end">
                  <div className="flex justify-end gap-1">
                    <Button size="sm" variant="outline" onClick={() => setPricing(o)}><Table2 className="size-3.5" aria-hidden />{t('offers.pricing')}</Button>
                    {o.status !== 'PENDING_VALIDATION' && (
                      <Button size="sm" variant="ghost" onClick={() => setEditing(o)} aria-label={t('common.edit')}><Pencil className="size-3.5" aria-hidden /></Button>
                    )}
                    {o.status === 'DRAFT' && <Button size="sm" onClick={() => setConfirm({ offer: o, action: 'submit' })}><Send className="size-3.5" aria-hidden />{t('offers.submit')}</Button>}
                    {o.status === 'PUBLISHED' && <Button size="sm" variant="ghost" onClick={() => setConfirm({ offer: o, action: 'suspend' })}><Pause className="size-3.5" aria-hidden />{t('offers.suspend')}</Button>}
                    {o.status === 'SUSPENDED' && <Button size="sm" variant="outline" onClick={() => setConfirm({ offer: o, action: 'resume' })}><Play className="size-3.5" aria-hidden />{t('offers.resume')}</Button>}
                  </div>
                </td>
              </tr>
            ))}
          </Table>
        )}
        <p className="mt-4 flex items-center gap-2 text-xs text-slate-500"><Calculator className="size-3.5" aria-hidden />{t('offers.pricingHint')}</p>
      </Card>
      <OfferFormModal tenantId={tenantId} offer={editing} onClose={() => setEditing(null)} />
      <RateCardsModal tenantId={tenantId} offer={pricing} onClose={() => setPricing(null)} />
      <ConfirmModal
        open={!!confirm}
        title={confirm ? t(`offers.confirm.${confirm.action}.title`, { name: confirm.offer.name }) : ''}
        message={confirm ? t(`offers.confirm.${confirm.action}.message`) : ''}
        tone={confirm?.action === 'suspend' ? 'danger' : 'primary'}
        loading={transition.isPending}
        error={transition.error}
        onClose={() => { setConfirm(null); transition.reset() }}
        onConfirm={run}
      />
    </>
  )
}

const EMPTY = {
  name: '', serviceType: 'STANDARD', transportMode: 'ROAD', scope: 'NATIONAL', maxWeightKg: '', maxLengthCm: '', homePickup: true, relayDropoff: false,
  codAllowed: false, codMaxAmount: '', estimatedDaysMin: '', estimatedDaysMax: '', acceptanceMode: 'MANUAL', responseSlaHours: 24, maxDeliveryAttempts: '',
}
const num = (v) => (v === '' || v == null ? null : Number(v))

/** Montée seulement quand elle est ouverte : chaque ouverture repart de l'offre choisie. */
function OfferFormModal({ offer, ...props }) {
  return offer ? <OfferForm offer={offer} {...props} /> : null
}

function OfferForm({ tenantId, offer, onClose }) {
  const { t } = useTranslation()
  const [form, setForm] = useState(() => ({ ...EMPTY, ...Object.fromEntries(Object.entries(offer).map(([k, v]) => [k, v ?? ''])) }))
  const save = useSaveOffer(tenantId, onClose)
  const set = (k) => (e) => setForm((f) => ({ ...f, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value }))
  const errors = save.error?.errors ?? {}
  const submit = (e) => {
    e.preventDefault()
    save.mutate({
      id: offer.id, name: form.name, serviceType: form.serviceType, transportMode: form.transportMode, scope: form.scope,
      maxWeightKg: num(form.maxWeightKg), maxLengthCm: num(form.maxLengthCm), homePickup: form.homePickup, relayDropoff: form.relayDropoff,
      codAllowed: form.codAllowed, codMaxAmount: form.codAllowed ? num(form.codMaxAmount) : null, currency: 'MAD',
      estimatedDaysMin: num(form.estimatedDaysMin), estimatedDaysMax: num(form.estimatedDaysMax), acceptanceMode: form.acceptanceMode,
      responseSlaHours: num(form.responseSlaHours) ?? 24, maxDeliveryAttempts: num(form.maxDeliveryAttempts), version: offer.version,
    })
  }
  const check = (k) => (
    <label className="flex items-center gap-2 text-[13px]"><input type="checkbox" checked={form[k]} onChange={set(k)} />{t(`catalog.${k === 'codAllowed' ? 'cod' : k}`)}</label>
  )

  return (
    <Modal open onClose={onClose} width="max-w-2xl" title={offer.id ? t('offers.editTitle', { name: offer.name }) : t('offers.add')}>
      <form className="grid gap-4 sm:grid-cols-2" onSubmit={submit}>
        {offer.status === 'PUBLISHED' && <p className="rounded-lg bg-amber-50 px-3 py-2 text-xs text-amber-800 sm:col-span-2">{t('offers.publishedHint')}</p>}
        <Field label={t('offers.name')} error={errors.name} className="sm:col-span-2">
          <input className="input" required maxLength={150} value={form.name} onChange={set('name')} />
        </Field>
        <Field label={t('deliveryFailure.offerLimit')} error={errors.maxDeliveryAttempts}>
          <input type="number" min="1" step="1" placeholder="3" className="input" value={form.maxDeliveryAttempts} onChange={set('maxDeliveryAttempts')} />
        </Field>
        <Field label={t('catalog.serviceTypeLabel')}>
          <select className="input" value={form.serviceType} onChange={set('serviceType')}>
            {SERVICE_TYPES.map((s) => <option key={s} value={s}>{t(`catalog.serviceType.${s}`)}</option>)}
          </select>
        </Field>
        <div className="grid grid-cols-2 gap-3">
          <Field label={t('offers.transportMode')}>
            <select className="input" value={form.transportMode} onChange={set('transportMode')}>
              {TRANSPORT_MODES.map((s) => <option key={s} value={s}>{t(`offers.mode.${s}`)}</option>)}
            </select>
          </Field>
          <Field label={t('offers.scope')}>
            <select className="input" value={form.scope} onChange={set('scope')}>
              {SCOPES.map((s) => <option key={s} value={s}>{t(`catalog.scope.${s}`)}</option>)}
            </select>
          </Field>
        </div>
        <Field label={t('offers.maxWeightKg')} error={errors.maxWeightKg}>
          <input className="input" type="number" min="0.001" step="any" value={form.maxWeightKg} onChange={set('maxWeightKg')} />
        </Field>
        <Field label={t('offers.maxLengthCm')} error={errors.maxLengthCm}>
          <input className="input" type="number" min="0.01" step="any" value={form.maxLengthCm} onChange={set('maxLengthCm')} />
        </Field>
        <Field label={t('offers.daysMin')}>
          <input className="input" type="number" min="0" max="90" value={form.estimatedDaysMin} onChange={set('estimatedDaysMin')} />
        </Field>
        <Field label={t('offers.daysMax')}>
          <input className="input" type="number" min="0" max="90" value={form.estimatedDaysMax} onChange={set('estimatedDaysMax')} />
        </Field>
        <div className="flex flex-wrap gap-4 sm:col-span-2">{check('homePickup')}{check('relayDropoff')}{check('codAllowed')}</div>
        {form.codAllowed && (
          <Field label={t('offers.codMax')} hint={t('offers.codMaxHint')}>
            <input className="input" type="number" min="0" step="any" value={form.codMaxAmount} onChange={set('codMaxAmount')} />
          </Field>
        )}
        <Field label={t('offers.acceptanceLabel')} hint={t(`offers.acceptanceHint.${form.acceptanceMode}`)} className={form.codAllowed ? '' : 'sm:col-span-1'}>
          <select className="input" value={form.acceptanceMode} onChange={set('acceptanceMode')}>
            {ACCEPTANCE_MODES.map((s) => <option key={s} value={s}>{t(`offers.acceptance.${s}`)}</option>)}
          </select>
        </Field>
        {form.acceptanceMode === 'MANUAL' && (
          <Field label={t('offers.sla')} error={errors.responseSlaHours}>
            <input className="input" type="number" min="1" max="168" required value={form.responseSlaHours} onChange={set('responseSlaHours')} />
          </Field>
        )}
        <div className="sm:col-span-2"><FormError error={save.error} /></div>
        <div className="-mx-6 -mb-5 flex justify-end gap-2 border-t border-line px-6 py-4 sm:col-span-2">
          <Button variant="outline" onClick={onClose}>{t('common.cancel')}</Button>
          <Button type="submit" loading={save.isPending}>{t('common.save')}</Button>
        </div>
      </form>
    </Modal>
  )
}
