import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Modal } from '@/components/ui/Modal'
import { Button } from '@/components/ui/Button'
import { Field } from '@/components/ui/Field'
import { FormError } from '@/components/ui/FormError'
import { dispatchApi } from '@/api/endpoints'
import { all, keys } from '@/api/queryClient'
import { useApiMutation } from '@/lib/useApiMutation'

export function DirectDeliveryModal({ mission, tenantId, onClose }) {
  const { t } = useTranslation()
  return <Modal open={!!mission} onClose={onClose} title={t('directDelivery.plan')}>
    {mission && <DeliveryForm key={mission.id} mission={mission} tenantId={tenantId} onClose={onClose} />}
  </Modal>
}

function DeliveryForm({ mission, tenantId, onClose }) {
  const { t } = useTranslation()
  const [date, setDate] = useState(mission.scheduledDate)
  const [start, setStart] = useState('')
  const [end, setEnd] = useState('')
  const valid = (!start && !end) || (start && end && end > start)
  const plan = useApiMutation({
    mutationFn: () => dispatchApi.planDelivery(tenantId, mission.id, { scheduledDate: date, version: mission.version,
      windowStart: start ? start + ':00Z' : null, windowEnd: end ? end + ':00Z' : null }),
    invalidate: [all.missions(tenantId), all.overview(tenantId), all.myMissions(tenantId), keys.myMissionNotifications(tenantId)],
    successMessage: () => t('directDelivery.planned'),
    onSuccess: onClose, silentErrors: true,
  })
  return <form className="space-y-4" onSubmit={e => { e.preventDefault(); if (valid) plan.mutate() }}>
    <p className="rounded-lg bg-slate-50 p-3 text-sm">{t('directDelivery.sameResources')}<br />
      <strong>{mission.assignment?.driverName} · {mission.assignment?.vehiclePlate}</strong>
    </p>
    <Field label={t('pickupPlanning.scheduledDate')}>
      <input className="input" type="date" min={mission.scheduledDate} value={date} onChange={e => setDate(e.target.value)} required />
    </Field>
    <Field label={t('pickupPlanning.windowStart')}>
      <input className="input" type="datetime-local" value={start} onChange={e => setStart(e.target.value)} />
    </Field>
    <Field label={t('pickupPlanning.windowEnd')} error={!valid ? t('pickupPlanning.invalidWindow') : undefined}>
      <input className="input" type="datetime-local" value={end} onChange={e => setEnd(e.target.value)} />
    </Field>
    <FormError error={plan.error} />
    <div className="flex justify-end gap-2">
      <Button variant="outline" onClick={onClose}>{t('common.cancel')}</Button>
      <Button type="submit" loading={plan.isPending} disabled={!date || !valid}>{t('directDelivery.plan')}</Button>
    </div>
  </form>
}
