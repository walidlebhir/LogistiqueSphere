import { useEffect } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { useTranslation } from 'react-i18next'
import { Modal } from '@/components/ui/Modal'
import { Button } from '@/components/ui/Button'
import { Field } from '@/components/ui/Field'
import { FormError } from '@/components/ui/FormError'
import { applyServerErrors } from '@/lib/formErrors'
import { useFieldError } from '@/lib/useFieldError'
import { useCreateSite } from './api'

const schema = z.object({
  kind: z.enum(['AGENCY', 'HUB']),
  name: z.string().trim().min(1, 'validation.required').max(200),
  code: z.string().trim().toUpperCase().min(1, 'validation.required').max(30),
  line1: z.string().trim().min(1, 'validation.required'),
  city: z.string().trim().min(1, 'validation.required'),
  postalCode: z.string().trim().optional(),
  relayPoint: z.boolean().default(false),
  capacityM3: z.union([z.literal(''), z.coerce.number().positive('validation.positive')]).optional(),
})

const empty = { kind: 'AGENCY', name: '', code: '', line1: '', city: '', postalCode: '', relayPoint: false, capacityM3: '' }

/** Ouverture d'une agence (POST /carrier/agencies) ou d'un hub (POST /carrier/hubs). ADMIN uniquement. */
export function SiteFormModal({ open, tenantId, onClose }) {
  const { t } = useTranslation()
  const { register, handleSubmit, reset, setError, formState, control } = useForm({ resolver: zodResolver(schema), defaultValues: empty })
  const kind = useWatch({ control, name: 'kind' })
  const err = useFieldError(formState)
  const create = useCreateSite(tenantId, onClose)

  useEffect(() => {
    if (open) {
      reset(empty)
      create.reset()
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open])

  const onSubmit = (v) =>
    create.mutate(
      {
        kind: v.kind,
        name: v.name,
        code: v.code,
        address: { line1: v.line1, city: v.city, postalCode: v.postalCode || null, countryCode: 'MA' },
        ...(v.kind === 'HUB' ? { capacityM3: v.capacityM3 === '' ? null : v.capacityM3 } : { relayPoint: v.relayPoint }),
      },
      { onError: (e) => applyServerErrors(e, setError, { 'address.line1': 'line1', 'address.city': 'city', 'address.postalCode': 'postalCode' }) },
    )

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={t('sites.createTitle')}
      footer={
        <>
          <Button variant="outline" onClick={onClose}>{t('common.cancel')}</Button>
          <Button type="submit" form="site-form" loading={create.isPending}>{t('common.save')}</Button>
        </>
      }
    >
      <form id="site-form" noValidate onSubmit={handleSubmit(onSubmit)} className="grid gap-4 sm:grid-cols-2">
        <Field label={t('sites.kind')}>
          <select className="input" {...register('kind')}>
            <option value="AGENCY">{t('status.siteKind.AGENCY')}</option>
            <option value="HUB">{t('status.siteKind.HUB')}</option>
          </select>
        </Field>
        <Field label={t('sites.code')} error={err('code')}>
          <input className="input font-mono uppercase" dir="ltr" placeholder="CASA-02" {...register('code')} />
        </Field>
        <Field label={t('sites.name')} error={err('name')} className="sm:col-span-2">
          <input className="input" {...register('name')} />
        </Field>
        <Field label={t('sites.address')} error={err('line1')} className="sm:col-span-2">
          <input className="input" {...register('line1')} />
        </Field>
        <Field label={t('sites.city')} error={err('city')}>
          <input className="input" {...register('city')} />
        </Field>
        <Field label={t('sites.postalCode')} error={err('postalCode')}>
          <input className="input" dir="ltr" {...register('postalCode')} />
        </Field>
        {kind === 'HUB' ? (
          <Field label={t('sites.capacity')} error={err('capacityM3')}>
            <input type="number" min="0" step="any" className="input" {...register('capacityM3')} />
          </Field>
        ) : (
          <label className="flex items-center gap-2 self-end pb-2.5 text-sm">
            <input type="checkbox" className="size-4 accent-brand" {...register('relayPoint')} />{t('sites.relayPoint')}
          </label>
        )}
        <FormError error={create.error} className="sm:col-span-2" />
      </form>
    </Modal>
  )
}
