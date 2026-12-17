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
import { INCIDENT_TYPES, useReportIncident } from './api'

const schema = z.object({
  type: z.enum(INCIDENT_TYPES),
  description: z.string().trim().min(5, 'validation.tooShort').max(2000),
  vehicleId: z.string().optional(),
  missionId: z.string().optional(),
})

/**
 * Signalement d'un incident (POST /incidents). Une panne ou un accident sur un véhicule
 * le fait passer hors service côté serveur (US-FLT-05).
 * `vehicles` / `missions` : listes facultatives pour rattacher l'incident (selon les droits de lecture).
 */
export function ReportIncidentModal({ open, onClose, tenantId, vehicles = [], missions = [], defaults = {} }) {
  const { t } = useTranslation()
  const { register, handleSubmit, reset, setError, formState } = useForm({ resolver: zodResolver(schema) })
  const err = useFieldError(formState)
  const report = useReportIncident(tenantId, onClose)

  useEffect(() => {
    if (open) {
      report.reset()
      reset({ type: 'DELAY', description: '', vehicleId: '', missionId: '', ...defaults })
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open])

  const onSubmit = (v) =>
    report.mutate(
      { type: v.type, description: v.description, vehicleId: v.vehicleId || null, missionId: v.missionId || null },
      { onError: (e) => applyServerErrors(e, setError) },
    )

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={t('incidents.reportTitle')}
      footer={
        <>
          <Button variant="outline" onClick={onClose}>{t('common.cancel')}</Button>
          <Button type="submit" form="incident-form" variant="danger" loading={report.isPending}>{t('incidents.report')}</Button>
        </>
      }
    >
      <form id="incident-form" noValidate onSubmit={handleSubmit(onSubmit)} className="space-y-4">
        <Field label={t('incidents.type')} error={err('type')}>
          <select className="input" {...register('type')}>
            {INCIDENT_TYPES.map((ty) => <option key={ty} value={ty}>{t(`status.incident.${ty}`)}</option>)}
          </select>
        </Field>
        <Field label={t('incidents.description')} error={err('description')}>
          <textarea className="input min-h-24" maxLength={2000} {...register('description')} />
        </Field>
        {vehicles.length > 0 && (
          <Field label={t('incidents.vehicle')} hint={t('incidents.vehicleHint')}>
            <select className="input" {...register('vehicleId')}>
              <option value="">{t('common.none')}</option>
              {vehicles.map((v) => <option key={v.id} value={v.id}>{v.plateNumber} · {v.label ?? ''}</option>)}
            </select>
          </Field>
        )}
        {missions.length > 0 && (
          <Field label={t('incidents.mission')}>
            <select className="input" {...register('missionId')}>
              <option value="">{t('common.none')}</option>
              {missions.map((m) => <option key={m.id} value={m.id}>{m.label ?? t(`status.mission.${m.type}`)}</option>)}
            </select>
          </Field>
        )}
        <FormError error={report.error} />
      </form>
    </Modal>
  )
}
