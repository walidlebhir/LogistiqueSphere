import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useForm, useWatch } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { BookUser, CircleCheck, Package } from 'lucide-react'
import { Modal } from '@/components/ui/Modal'
import { Button } from '@/components/ui/Button'
import { Field } from '@/components/ui/Field'
import { FormError } from '@/components/ui/FormError'
import { applyServerErrors } from '@/lib/formErrors'
import { useFieldError } from '@/lib/useFieldError'
import { useDebounce } from '@/lib/useDebounce'
import { formatMoney } from '@/lib/format'
import { useCreateShipment, usePublishedCarriers, useRecipients } from './api'

/** Nombre décimal facultatif saisi en texte (virgule ou point) → nombre, vide → undefined. */
const optionalNumber = (max) =>
  z.preprocess(
    (v) => (v === '' || v == null ? undefined : Number(String(v).replace(',', '.'))),
    z.number({ error: 'validation.positive' }).positive('validation.positive').max(max).optional(),
  )

/**
 * ManualShipmentRequest : un seul colis. Nom, téléphone, adresse, ville, poids et contenu obligatoires ;
 * référence facultative (générée par le serveur), dimensions et montants facultatifs.
 */
const schema = z.object({
  orderReference: z.string().trim().max(100).optional(),
  recipientName: z.string().trim().min(1, 'validation.required').max(150),
  recipientPhone: z.string().trim().regex(/^[+0-9 ().-]{6,30}$/, 'validation.phone'),
  addressLine1: z.string().trim().min(1, 'validation.required').max(255),
  city: z.string().trim().min(1, 'validation.required').max(100),
  postalCode: z.string().trim().max(20).optional(),
  countryCode: z.string().regex(/^[A-Z]{2}$/, 'validation.country'),
  weightKg: z.preprocess((v) => (v === '' || v == null ? undefined : Number(String(v).replace(',', '.'))),
    z.number({ error: 'validation.positive' }).positive('validation.positive').max(9_999_999)),
  lengthCm: optionalNumber(999_999),
  widthCm: optionalNumber(999_999),
  heightCm: optionalNumber(999_999),
  contents: z.string().trim().min(1, 'validation.required').max(255),
  declaredValue: optionalNumber(1e12),
  codAmount: optionalNumber(1e12),
  carrierTenantId: z.string().optional(),
  saveRecipient: z.boolean().optional(),
})

const EMPTY = {
  orderReference: '', recipientName: '', recipientPhone: '', addressLine1: '', city: '', postalCode: '', countryCode: 'MA',
  weightKg: '', lengthCm: '', widthCm: '', heightCm: '', contents: '', declaredValue: '', codAmount: '', carrierTenantId: '',
  saveRecipient: true,
}

/**
 * Nouvelle expédition unitaire (un seul colis, sans fichier) : destinataire repris du carnet ou saisi,
 * colis, contre-remboursement et choix du transporteur. La demande créée est « prête », comme une ligne importée.
 */
export function NewShipmentModal(props) {
  // Montée seulement quand elle est ouverte : chaque ouverture repart d'un formulaire vierge.
  return props.open ? <NewShipmentBody {...props} /> : null
}

function NewShipmentBody({ open, onClose }) {
  const { t } = useTranslation()
  const [created, setCreated] = useState(null)
  const [search, setSearch] = useState('')
  const q = useDebounce(search)
  const { register, handleSubmit, reset, setValue, setError, control, formState } = useForm({ resolver: zodResolver(schema), defaultValues: EMPTY })
  const err = useFieldError(formState)
  const fixedCarrier = !!useWatch({ control, name: 'carrierTenantId' })
  const [chooseCarrier, setChooseCarrier] = useState(false)
  const carriers = usePublishedCarriers(open && chooseCarrier)
  const recipients = useRecipients({ search: q || undefined, size: 5 })
  const create = useCreateShipment(setCreated)

  /** Reprend un destinataire du carnet : les champs restent modifiables. */
  const pick = (r) => {
    setValue('recipientName', r.contactName, { shouldValidate: true })
    setValue('recipientPhone', r.contactPhone ?? '', { shouldValidate: true })
    setValue('addressLine1', [r.line1, r.line2].filter(Boolean).join(', '), { shouldValidate: true })
    setValue('city', r.city, { shouldValidate: true })
    setValue('postalCode', r.postalCode ?? '')
    setValue('countryCode', r.countryCode ?? 'MA')
    setValue('saveRecipient', false)
    setSearch('')
  }

  const submit = (v) =>
    create.mutate(
      {
        ...v,
        orderReference: v.orderReference || null,
        postalCode: v.postalCode || null,
        carrierTenantId: chooseCarrier && v.carrierTenantId ? v.carrierTenantId : null,
        currency: 'MAD',
        saveRecipient: !!v.saveRecipient,
      },
      { onError: (e) => applyServerErrors(e, setError) },
    )

  const carrierMissing = chooseCarrier && !fixedCarrier

  return (
    <Modal
      open={open}
      onClose={onClose}
      width="max-w-3xl"
      title={t('pro.newShipment.title')}
      footer={
        created ? (
          <>
            <Button variant="outline" onClick={() => { reset(EMPTY); setCreated(null); create.reset() }}>{t('pro.newShipment.another')}</Button>
            <Button onClick={onClose}>{t('common.close')}</Button>
          </>
        ) : (
          <>
            <Button variant="outline" onClick={onClose}>{t('common.cancel')}</Button>
            <Button type="submit" form="new-shipment" loading={create.isPending} disabled={carrierMissing}>
              <Package className="size-4" aria-hidden />{t('pro.newShipment.submit')}
            </Button>
          </>
        )
      }
    >
      {created ? (
        <div className="flex flex-col items-center gap-3 py-6 text-center">
          <span className="grid size-12 place-items-center rounded-full bg-green-50 text-green-600"><CircleCheck className="size-6" aria-hidden /></span>
          <p className="font-bold">{t('pro.newShipment.doneTitle', { ref: created.orderReference })}</p>
          <p className="max-w-md text-sm text-slate-500">
            {t('pro.newShipment.doneText', { name: created.recipientName, city: created.city })}
            {created.codAmount ? ` ${t('pro.newShipment.doneCod', { amount: formatMoney(created.codAmount, created.currency) })}` : ''}
          </p>
        </div>
      ) : (
        <form id="new-shipment" noValidate onSubmit={handleSubmit(submit)} className="grid gap-5">
          {/* Destinataire : recherche dans le carnet partagé, ou saisie libre */}
          <section className="grid gap-4 sm:grid-cols-2">
            <h3 className="text-xs font-bold uppercase tracking-wide text-slate-400 sm:col-span-2">{t('pro.newShipment.recipient')}</h3>
            <div className="relative sm:col-span-2">
              <label className="flex items-center gap-2 rounded-[10px] border border-dashed border-line px-3 py-2 text-slate-400 focus-within:border-brand">
                <BookUser className="size-4 shrink-0" aria-hidden />
                <span className="sr-only">{t('pro.newShipment.fromBook')}</span>
                <input
                  type="search"
                  value={search}
                  onChange={(e) => setSearch(e.target.value)}
                  placeholder={t('pro.newShipment.fromBook')}
                  className="w-full bg-transparent text-[13px] text-ink outline-none placeholder:text-slate-400"
                />
              </label>
              {search && (
                <ul className="absolute inset-x-0 top-full z-10 mt-1 max-h-56 overflow-y-auto rounded-xl border border-line bg-white py-1 shadow-xl">
                  {(recipients.data?.content ?? []).length === 0 ? (
                    <li className="px-3 py-2 text-sm text-slate-500">{t('pro.newShipment.noMatch')}</li>
                  ) : (
                    recipients.data.content.map((r) => (
                      <li key={r.id}>
                        <button type="button" onClick={() => pick(r)} className="block w-full px-3 py-2 text-start hover:bg-slate-50">
                          <span className="block text-sm font-semibold">{r.contactName}</span>
                          <span className="block text-xs text-slate-500"><bdi>{r.city}</bdi> · <span dir="ltr">{r.contactPhone}</span></span>
                        </button>
                      </li>
                    ))
                  )}
                </ul>
              )}
            </div>
            <Field label={t('pro.recipients.colName')} error={err('recipientName')}><input className="input" placeholder={t('pro.newShipment.ph.name')} {...register('recipientName')} /></Field>
            <Field label={t('pro.recipients.colPhone')} error={err('recipientPhone')}><input type="tel" className="input" dir="ltr" placeholder={t('pro.newShipment.ph.phone')} {...register('recipientPhone')} /></Field>
            <Field label={t('pro.register.address')} error={err('addressLine1')} className="sm:col-span-2"><input className="input" placeholder={t('pro.newShipment.ph.address')} {...register('addressLine1')} /></Field>
            <Field label={t('pro.register.city')} error={err('city')}><input className="input" placeholder={t('pro.newShipment.ph.city')} {...register('city')} /></Field>
            <div className="grid grid-cols-[1fr_96px] gap-3">
              <Field label={t('pro.register.postalCode')} error={err('postalCode')}><input className="input" dir="ltr" placeholder={t('pro.newShipment.ph.postal')} {...register('postalCode')} /></Field>
              <Field label={t('pro.newShipment.country')} error={err('countryCode')}><input className="input uppercase" dir="ltr" maxLength={2} placeholder={t('pro.newShipment.ph.country')} {...register('countryCode', { setValueAs: (v) => String(v ?? '').toUpperCase() })} /></Field>
            </div>
            <label className="flex items-center gap-2 text-sm text-slate-600 sm:col-span-2">
              <input type="checkbox" {...register('saveRecipient')} />{t('pro.newShipment.saveRecipient')}
            </label>
          </section>

          {/* Colis */}
          <section className="grid gap-4 sm:grid-cols-4">
            <h3 className="text-xs font-bold uppercase tracking-wide text-slate-400 sm:col-span-4">{t('pro.newShipment.parcel')}</h3>
            <Field label={t('pro.newShipment.contents')} error={err('contents')} className="sm:col-span-3"><input className="input" placeholder={t('pro.newShipment.ph.contents')} {...register('contents')} /></Field>
            <Field label={t('pro.newShipment.weight')} error={err('weightKg')}><input className="input" inputMode="decimal" dir="ltr" placeholder={t('pro.newShipment.ph.weight')} {...register('weightKg')} /></Field>
            <Field label={t('pro.newShipment.length')} error={err('lengthCm')}><input className="input" inputMode="decimal" dir="ltr" placeholder={t('pro.newShipment.ph.length')} {...register('lengthCm')} /></Field>
            <Field label={t('pro.newShipment.width')} error={err('widthCm')}><input className="input" inputMode="decimal" dir="ltr" placeholder={t('pro.newShipment.ph.width')} {...register('widthCm')} /></Field>
            <Field label={t('pro.newShipment.height')} error={err('heightCm')}><input className="input" inputMode="decimal" dir="ltr" placeholder={t('pro.newShipment.ph.height')} {...register('heightCm')} /></Field>
            <Field label={t('pro.newShipment.reference')} error={err('orderReference')} hint={t('pro.newShipment.referenceHint')}><input className="input" dir="ltr" placeholder={t('pro.newShipment.ph.reference')} {...register('orderReference')} /></Field>
          </section>

          {/* Montants et transporteur */}
          <section className="grid gap-4 sm:grid-cols-2">
            <h3 className="text-xs font-bold uppercase tracking-wide text-slate-400 sm:col-span-2">{t('pro.newShipment.payment')}</h3>
            <Field label={t('pro.newShipment.cod')} error={err('codAmount')} hint={t('pro.newShipment.codHint')}><input className="input" inputMode="decimal" dir="ltr" placeholder={t('pro.newShipment.ph.cod')} {...register('codAmount')} /></Field>
            <Field label={t('pro.newShipment.declared')} error={err('declaredValue')}><input className="input" inputMode="decimal" dir="ltr" placeholder={t('pro.newShipment.ph.declared')} {...register('declaredValue')} /></Field>
            <Field label={t('pro.import.strategy')}>
              <select className="input" value={chooseCarrier ? 'FIXED_CARRIER' : 'CHEAPEST'} onChange={(e) => setChooseCarrier(e.target.value === 'FIXED_CARRIER')}>
                {['CHEAPEST', 'FIXED_CARRIER'].map((s) => <option key={s} value={s}>{t(`status.carrierStrategy.${s}`)}</option>)}
              </select>
            </Field>
            {chooseCarrier && (
              <Field label={t('pro.import.carrier')} error={carrierMissing ? t('pro.import.carrierRequired') : undefined}>
                <select className="input" disabled={carriers.isPending} {...register('carrierTenantId')}>
                  <option value="">{t('pro.import.chooseCarrier')}</option>
                  {(carriers.data ?? []).map((c) => <option key={c.tenantId} value={c.tenantId}>{c.displayName || c.legalName}</option>)}
                </select>
              </Field>
            )}
          </section>
          <FormError error={create.error} />
        </form>
      )}
    </Modal>
  )
}
