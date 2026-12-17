import { useEffect } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { useTranslation } from 'react-i18next'
import { Modal } from '@/components/ui/Modal'
import { Button } from '@/components/ui/Button'
import { Field } from '@/components/ui/Field'
import { FormError } from '@/components/ui/FormError'
import { applyServerErrors } from '@/lib/formErrors'
import { useFieldError } from '@/lib/useFieldError'
import { EQUIPMENT, VEHICLE_TYPES, useSaveVehicle } from './api'

const positive = z.coerce.number({ message: 'validation.positive' }).positive('validation.positive').max(99_999_999)

/** Schéma aligné sur CreateVehicleRequest / UpdateVehicleRequest (messages = clés i18n). */
const schema = z.object({
  plateNumber: z.string().trim().toUpperCase().min(1, 'validation.required').max(20),
  label: z.string().trim().max(100).optional(),
  type: z.enum(VEHICLE_TYPES),
  maxWeightKg: positive,
  maxVolumeM3: positive,
  agencyId: z.string().optional(),
  equipment: z.array(z.string()).default([]),
  insuranceExpiry: z.string().optional(),
  inspectionExpiry: z.string().optional(),
})

const empty = { plateNumber: '', label: '', type: 'VAN', maxWeightKg: '', maxVolumeM3: '', agencyId: '', equipment: [], insuranceExpiry: '', inspectionExpiry: '' }

/**
 * Création (POST /vehicles) ou modification (PUT /vehicles/{id} avec version) d'un véhicule.
 * L'immatriculation et le type ne se modifient pas après création (règle du backend).
 * Erreurs gérées : PLATE_ALREADY_EXISTS (409), QUOTA_EXCEEDED (403), STALE_VERSION (409), champs (400).
 */
export function VehicleFormModal({ open, vehicle, sites, tenantId, onClose }) {
  const { t } = useTranslation()
  const { register, handleSubmit, reset, setError, formState } = useForm({ resolver: zodResolver(schema), defaultValues: empty })
  const err = useFieldError(formState)
  const save = useSaveVehicle(tenantId, onClose)
  const editing = !!vehicle

  useEffect(() => {
    if (!open) return
    save.reset()
    reset(vehicle ? { ...empty, ...Object.fromEntries(Object.entries(vehicle).map(([k, v]) => [k, v ?? ''])), equipment: vehicle.equipment ?? [] } : empty)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, vehicle])

  const onSubmit = (v) => {
    const body = {
      label: v.label || null,
      maxWeightKg: v.maxWeightKg,
      maxVolumeM3: v.maxVolumeM3,
      agencyId: v.agencyId || null,
      equipment: v.equipment,
      insuranceExpiry: v.insuranceExpiry || null,
      inspectionExpiry: v.inspectionExpiry || null,
    }
    save.mutate(
      { vehicle, body: editing ? body : { ...body, plateNumber: v.plateNumber, type: v.type } },
      { onError: (e) => applyServerErrors(e, setError) },
    )
  }

  return (
    <Modal
      open={open}
      onClose={onClose}
      width="max-w-2xl"
      title={editing ? t('fleet.editTitle', { plate: vehicle.plateNumber }) : t('fleet.createTitle')}
      footer={
        <>
          <Button variant="outline" onClick={onClose}>{t('common.cancel')}</Button>
          <Button type="submit" form="vehicle-form" loading={save.isPending}>{t('common.save')}</Button>
        </>
      }
    >
      <form id="vehicle-form" onSubmit={handleSubmit(onSubmit)} noValidate className="grid gap-4 sm:grid-cols-2">
        <Field label={t('fleet.plateNumber')} error={err('plateNumber')}>
          <input className="input font-mono uppercase" dir="ltr" placeholder="12345-A-6" disabled={editing} {...register('plateNumber')} />
        </Field>
        <Field label={t('fleet.label')} error={err('label')}>
          <input className="input" placeholder="Renault Master" {...register('label')} />
        </Field>
        <Field label={t('fleet.type')} error={err('type')}>
          <select className="input" disabled={editing} {...register('type')}>
            {VEHICLE_TYPES.map((ty) => <option key={ty} value={ty}>{t(`status.vehicleType.${ty}`)}</option>)}
          </select>
        </Field>
        <Field label={t('fleet.site')} error={err('agencyId')}>
          <select className="input" {...register('agencyId')}>
            <option value="">{t('common.none')}</option>
            {sites.filter((s) => s.status === 'ACTIVE').map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
          </select>
        </Field>
        <Field label={t('fleet.maxWeight')} error={err('maxWeightKg')}>
          <input type="number" step="any" min="0" className="input" {...register('maxWeightKg')} />
        </Field>
        <Field label={t('fleet.maxVolume')} error={err('maxVolumeM3')}>
          <input type="number" step="any" min="0" className="input" {...register('maxVolumeM3')} />
        </Field>
        <Field label={t('fleet.insuranceExpiry')} error={err('insuranceExpiry')}>
          <input type="date" className="input" {...register('insuranceExpiry')} />
        </Field>
        <Field label={t('fleet.inspectionExpiry')} error={err('inspectionExpiry')}>
          <input type="date" className="input" {...register('inspectionExpiry')} />
        </Field>
        <fieldset className="sm:col-span-2">
          <legend className="label">{t('fleet.equipment')}</legend>
          <div className="flex flex-wrap gap-4">
            {EQUIPMENT.map((e) => (
              <label key={e} className="flex items-center gap-2 text-sm">
                <input type="checkbox" value={e} className="size-4 accent-brand" {...register('equipment')} />
                {t(`fleet.equip.${e}`)}
              </label>
            ))}
          </div>
        </fieldset>
        <FormError error={save.error} className="sm:col-span-2" />
      </form>
    </Modal>
  )
}
