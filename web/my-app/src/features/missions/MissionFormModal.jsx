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
import { MISSION_TYPES, useCreateMission, useRescheduleMission } from './api'
import { localIsoDate } from '@/lib/useToday'

/** Convertit « 2026-12-15 » + « 09:30 » (heure locale) en ISO UTC, comme l'attend le backend. */
const toIso = (date, time) => (date && time ? new Date(`${date}T${time}`).toISOString() : null)
const toTime = (iso) => (iso ? new Date(iso).toTimeString().slice(0, 5) : '')

const schema = z
  .object({
    type: z.enum(MISSION_TYPES),
    label: z.string().trim().max(200).optional(),
    agencyId: z.string().optional(),
    scheduledDate: z.string().min(1, 'validation.required'),
    start: z.string().optional(),
    end: z.string().optional(),
    routeOrder: z.union([z.literal(''), z.coerce.number().int().min(0)]).optional(),
  })
  .refine((v) => !v.start || !v.end || v.end > v.start, { path: ['end'], message: 'missions.windowInvalid' })

/**
 * Création (POST /missions) ou replanification (PUT /missions/{id}/schedule) d'une mission.
 * Les créneaux sont saisis dans le fuseau local et envoyés en UTC (skill i18n-rtl §9).
 */
export function MissionFormModal({ open, mission, sites, tenantId, onClose }) {
  const { t } = useTranslation()
  const editing = !!mission
  const { register, handleSubmit, reset, setError, formState } = useForm({ resolver: zodResolver(schema) })
  const err = useFieldError(formState)
  const create = useCreateMission(tenantId, onClose)
  const reschedule = useRescheduleMission(tenantId, onClose)
  const mutation = editing ? reschedule : create

  useEffect(() => {
    if (!open) return
    create.reset()
    reschedule.reset()
    reset(
      mission
        ? { type: mission.type, label: mission.label ?? '', agencyId: mission.agencyId ?? '', scheduledDate: mission.scheduledDate, start: toTime(mission.windowStart), end: toTime(mission.windowEnd), routeOrder: mission.routeOrder ?? '' }
        : { type: 'PICKUP', label: '', agencyId: sites.find((s) => s.kind === 'AGENCY' && s.status === 'ACTIVE')?.id ?? '', scheduledDate: localIsoDate(), start: '', end: '', routeOrder: '' },
    )
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, mission])

  const onSubmit = (v) => {
    const body = {
      label: v.label || null,
      scheduledDate: v.scheduledDate,
      windowStart: toIso(v.scheduledDate, v.start),
      windowEnd: toIso(v.scheduledDate, v.end),
      routeOrder: v.routeOrder === '' || v.routeOrder == null ? null : Number(v.routeOrder),
    }
    const payload = editing ? { mission, ...body } : { ...body, type: v.type, agencyId: v.agencyId || null }
    mutation.mutate(payload, { onError: (e) => applyServerErrors(e, setError, { windowStart: 'start', windowEnd: 'end' }) })
  }

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={editing ? t('missions.rescheduleTitle') : t('missions.createTitle')}
      footer={
        <>
          <Button variant="outline" onClick={onClose}>{t('common.cancel')}</Button>
          <Button type="submit" form="mission-form" loading={mutation.isPending}>{t('common.save')}</Button>
        </>
      }
    >
      <form id="mission-form" noValidate onSubmit={handleSubmit(onSubmit)} className="grid gap-4 sm:grid-cols-2">
        <Field label={t('missions.type')} error={err('type')}>
          <select className="input" disabled={editing} {...register('type')}>
            {MISSION_TYPES.map((ty) => <option key={ty} value={ty}>{t(`status.mission.${ty}`)}</option>)}
          </select>
        </Field>
        <Field label={t('missions.agency')} error={err('agencyId')}>
          <select className="input" disabled={editing} {...register('agencyId')}>
            <option value="">{t('missions.defaultAgency')}</option>
            {sites.filter((s) => s.kind === 'AGENCY' && s.status === 'ACTIVE').map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
          </select>
        </Field>
        <Field label={t('missions.label')} error={err('label')} className="sm:col-span-2" hint={t('missions.labelHint')}>
          <input className="input" {...register('label')} />
        </Field>
        <Field label={t('missions.scheduledDate')} error={err('scheduledDate')}>
          <input type="date" className="input" {...register('scheduledDate')} />
        </Field>
        <Field label={t('missions.routeOrder')} error={err('routeOrder')}>
          <input type="number" min="0" className="input" {...register('routeOrder')} />
        </Field>
        <Field label={t('missions.windowStart')} error={err('start')}>
          <input type="time" className="input" {...register('start')} />
        </Field>
        <Field label={t('missions.windowEnd')} error={err('end')}>
          <input type="time" className="input" {...register('end')} />
        </Field>
        <FormError error={mutation.error} className="sm:col-span-2" />
      </form>
    </Modal>
  )
}
