import { useRef, useState } from 'react'
import { useMutation } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { myMissionsApi } from '@/api/endpoints'
import { Button } from '@/components/ui/Button'
import { errorMessage } from '@/lib/errorMessage'

const REASONS = ['ABSENT', 'WRONG_ADDRESS', 'REFUSED', 'ACCESS_DENIED', 'DAMAGED', 'OTHER']

export function DeliveryFailureForm({ tenantId, mission, refresh }) {
  const { t } = useTranslation()
  const [reason, setReason] = useState('ABSENT')
  const [comment, setComment] = useState('')
  const [photo, setPhoto] = useState(null)
  const uploaded = useRef(null)
  const intent = useRef(null)
  const requiredPhoto = ['ABSENT', 'DAMAGED'].includes(reason)
  const request = useMutation({
    mutationFn: async () => {
      if (photo && !uploaded.current) uploaded.current = (await myMissionsApi.uploadDeliveryFailurePhoto(tenantId, mission.id, photo)).id
      intent.current ??= { key: crypto.randomUUID(), body: { reason, comment: comment.trim() || null,
        photoId: uploaded.current, occurredAt: new Date().toISOString() } }
      return myMissionsApi.failDelivery(tenantId, mission.id, intent.current.body, intent.current.key)
    },
    onSuccess: refresh,
  })
  const change = (setter, value) => { setter(value); intent.current = null; request.reset() }
  const permitted = (!requiredPhoto || photo) && (reason !== 'OTHER' || comment.trim()) && (!photo || photo.size <= 5 * 1024 * 1024)
  if (request.isSuccess) return <p role="status" className="rounded-lg bg-amber-50 p-3 text-sm font-semibold text-amber-800">{t('deliveryFailure.recorded')}</p>
  return <form className="space-y-3 rounded-lg border border-amber-200 p-3" onSubmit={e => { e.preventDefault(); if (permitted && !request.isPending) request.mutate() }}>
    <label className="block text-sm">{t('deliveryFailure.reason')}
      <select className="input mt-1 w-full" value={reason} disabled={request.isPending} onChange={e => change(setReason, e.target.value)}>
        {REASONS.map(r => <option key={r} value={r}>{t(`failReason.${r}`)}</option>)}
      </select>
    </label>
    <label className="block text-sm">{t('deliveryFailure.comment')}
      <textarea className="input mt-1 w-full" rows={3} maxLength={500} required={reason === 'OTHER'} value={comment} disabled={request.isPending} onChange={e => change(setComment, e.target.value)} />
    </label>
    <label className="block text-sm">{t(requiredPhoto ? 'deliveryFailure.photoRequired' : 'deliveryFailure.photoOptional')}
      <input className="input mt-1 w-full" type="file" accept="image/png,image/jpeg" capture="environment" required={requiredPhoto}
        disabled={request.isPending} onChange={e => { uploaded.current = null; change(setPhoto, e.target.files?.[0] ?? null) }} />
    </label>
    {photo?.size > 5 * 1024 * 1024 && <p role="alert" className="text-sm text-red-700">{t('deliveryFailure.photoSize')}</p>}
    <p className="text-xs text-slate-500">{t('deliveryFailure.privateEvidence')}</p>
    {request.isError && <p role="alert" className="rounded-lg bg-red-50 p-2 text-sm text-red-700">{errorMessage(request.error)}</p>}
    <Button type="submit" disabled={!permitted || request.isPending} loading={request.isPending}>{t('deliveryFailure.confirm')}</Button>
  </form>
}
