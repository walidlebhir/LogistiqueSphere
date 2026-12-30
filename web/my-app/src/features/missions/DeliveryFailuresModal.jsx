import { useState } from 'react'
import { Link } from 'react-router'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { Camera, CalendarClock } from 'lucide-react'
import { dispatchApi } from '@/api/endpoints'
import { all } from '@/api/queryClient'
import { Modal } from '@/components/ui/Modal'
import { Button } from '@/components/ui/Button'
import { Pager } from '@/components/ui/Pager'
import { Field } from '@/components/ui/Field'
import { ErrorState, EmptyState, TableSkeleton } from '@/components/ui/States'
import { formatDate } from '@/lib/format'
import { errorMessage } from '@/lib/errorMessage'
import { useToday } from '@/lib/useToday'

export function DeliveryFailuresModal({ open, tenantId, drivers, vehicles, onClose }) {
  const { t } = useTranslation()
  const [page, setPage] = useState(0)
  const [selected, setSelected] = useState(null)
  const [photoError, setPhotoError] = useState('')
  const queue = useQuery({ queryKey: ['tenant', tenantId, 'delivery-failures', page],
    queryFn: () => dispatchApi.deliveryFailures(tenantId, { page, size: 20 }), enabled: open, refetchInterval: open ? 15000 : false })
  const download = async (row) => {
    setPhotoError('')
    try {
      const blob = await dispatchApi.deliveryFailurePhoto(tenantId, row.missionId, row.photoId)
      if (!(blob instanceof Blob) || !['image/png', 'image/jpeg'].includes(blob.type)) throw new Error('Invalid image')
      const url = URL.createObjectURL(blob)
      const a = document.createElement('a'); a.href = url; a.download = `delivery-failure.${blob.type === 'image/png' ? 'png' : 'jpg'}`; a.click()
      setTimeout(() => URL.revokeObjectURL(url), 1000)
    } catch (e) { setPhotoError(errorMessage(e)) }
  }
  return <Modal open={open} onClose={() => { setSelected(null); onClose() }} width="max-w-3xl" title={t('deliveryFailure.queue')}>
    {selected ? <RetryForm key={selected.missionId} row={selected} tenantId={tenantId} drivers={drivers} vehicles={vehicles} onClose={() => setSelected(null)} /> : <>
      {queue.isPending ? <TableSkeleton /> : queue.isError ? <ErrorState error={queue.error} onRetry={queue.refetch} /> :
        !queue.data.content.length ? <EmptyState message={t('deliveryFailure.empty')} /> : <div className="space-y-3">
          {queue.data.content.map(row => <article key={row.missionId} className="space-y-2 rounded-xl border border-line p-3">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <Link dir="ltr" className="font-mono text-sm font-semibold text-brand hover:underline" to={`/t/${tenantId}/tracking/${row.shipmentId}`} onClick={onClose}>{row.trackingNumber}</Link>
              <span className="rounded-md bg-orange-50 px-2 py-1 text-xs font-semibold text-orange-800">{t('deliveryFailure.attempts', { count: row.attempts, max: row.maxAttempts })}</span>
            </div>
            <p className="text-sm">{t(`failReason.${row.reason}`)} · {formatDate(row.failedAt, { dateStyle: 'short', timeStyle: 'short' })}</p>
            {row.comment && <p className="whitespace-pre-wrap break-words text-sm text-slate-600">{row.comment}</p>}
            {row.decisionRequired && <p role="status" className="rounded-lg bg-red-50 p-2 text-sm font-medium text-red-700">{t('deliveryFailure.decisionRequired')}</p>}
            {row.activeRetry && <p className="text-sm text-slate-600">{t('deliveryFailure.activeRetry')}</p>}
            <div className="flex flex-wrap gap-2">
              {row.photoId && <Button variant="outline" size="sm" onClick={() => download(row)}><Camera className="size-4" aria-hidden />{t('deliveryFailure.downloadPhoto')}</Button>}
              {row.canRetry && <Button size="sm" onClick={() => setSelected(row)}><CalendarClock className="size-4" aria-hidden />{t('deliveryFailure.retry')}</Button>}
            </div>
          </article>)}
          {photoError && <p role="alert" className="text-sm text-red-700">{photoError}</p>}
          <Pager page={page} totalPages={queue.data.totalPages} total={queue.data.totalElements} onChange={setPage} />
        </div>}
    </>}
  </Modal>
}

function RetryForm({ row, tenantId, drivers, vehicles, onClose }) {
  const { t } = useTranslation()
  const qc = useQueryClient()
  const today = useToday()
  const tomorrow = useToday(1)
  const [date, setDate] = useState(tomorrow)
  const [start, setStart] = useState('')
  const [end, setEnd] = useState('')
  const validWindow = !start && !end || !!start && !!end && start < end
  const [driverId, setDriverId] = useState('')
  const [vehicleId, setVehicleId] = useState('')
  const candidates = drivers.filter(d => d.agencyId === row.agencyId && d.employeeStatus === 'ACTIVE' && d.availability === 'AVAILABLE' && d.licenseExpiry >= date)
  const driver = candidates.find(d => d.id === driverId)
  const usable = vehicles.filter(v => v.agencyId === row.agencyId && !v.archivedAt &&
    (v.status === 'AVAILABLE' || (v.status === 'IN_USE' && v.id === driver?.currentVehicleId)) &&
    (!v.insuranceExpiry || v.insuranceExpiry >= date) && (!v.inspectionExpiry || v.inspectionExpiry >= date))
  const plan = useMutation({
    mutationFn: () => dispatchApi.retryDelivery(tenantId, row.missionId, { scheduledDate: date, version: row.version, driverId, vehicleId,
      windowStart: start ? new Date(start).toISOString() : null, windowEnd: end ? new Date(end).toISOString() : null }),
    onSuccess: async () => { await Promise.all([['tenant', tenantId, 'delivery-failures'], all.missions(tenantId), all.myMissions(tenantId), all.overview(tenantId)].map(queryKey => qc.invalidateQueries({ queryKey }))); onClose() },
  })
  const valid = !!date && date >= today && validWindow && !!driver && usable.some(v => v.id === vehicleId)
  return <form className="space-y-4" onSubmit={e => { e.preventDefault(); if (valid && !plan.isPending) plan.mutate() }}>
    <p className="font-mono text-sm" dir="ltr">{row.trackingNumber}</p>
    <Field label={t('pickupPlanning.scheduledDate')}><input type="date" className="input" min={today} value={date} required onChange={e => { setDate(e.target.value); setDriverId(''); setVehicleId('') }} /></Field>
    <Field label={t('pickupPlanning.windowStart')}><input type="datetime-local" className="input" value={start} disabled={plan.isPending} onChange={e => setStart(e.target.value)} /></Field>
    <Field label={t('pickupPlanning.windowEnd')} error={!validWindow ? t('pickupPlanning.invalidWindow') : undefined}><input type="datetime-local" className="input" value={end} disabled={plan.isPending} onChange={e => setEnd(e.target.value)} /></Field>
    <Field label={t('dispatch.driver')}><select className="input" value={driverId} required onChange={e => { setDriverId(e.target.value); setVehicleId('') }}>
      <option value="">{t('dispatch.chooseDriver')}</option>
      {candidates.map(d => <option key={d.id} value={d.id}>{d.fullName}</option>)}
    </select></Field>
    <Field label={t('dispatch.vehicle')}><select className="input" value={vehicleId} required onChange={e => setVehicleId(e.target.value)}>
      <option value="">{t('deliveryFailure.chooseVehicle')}</option>
      {usable.map(v => <option key={v.id} value={v.id}>{v.plateNumber ?? v.registrationNumber ?? v.plate}</option>)}
    </select></Field>
    {plan.isError && <p role="alert" className="text-sm text-red-700">{errorMessage(plan.error)}</p>}
    <div className="flex justify-end gap-2"><Button type="button" variant="outline" onClick={onClose}>{t('common.cancel')}</Button>
      <Button type="submit" loading={plan.isPending} disabled={!valid || plan.isPending}>{t('deliveryFailure.retry')}</Button></div>
  </form>
}
