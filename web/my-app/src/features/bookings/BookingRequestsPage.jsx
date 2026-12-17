import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Check, CheckCheck, Clock, X } from 'lucide-react'
import { PageHeader } from '@/components/ui/PageHeader'
import { Button } from '@/components/ui/Button'
import { Card } from '@/components/ui/Card'
import { Table } from '@/components/ui/Table'
import { Modal } from '@/components/ui/Modal'
import { Field } from '@/components/ui/Field'
import { FormError } from '@/components/ui/FormError'
import { Pager } from '@/components/ui/Pager'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { FilterTabs } from '@/components/ui/Toolbar'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { cn } from '@/lib/cn'
import { formatDate, formatMoney, formatNumber } from '@/lib/format'
import { useTenant } from '@/lib/useTenant'
import { REJECTION_REASONS, rejectionLabel, useAcceptBooking, useAcceptBookings, useCarrierBookings, useRejectBooking } from './api'

const STATUSES = ['PENDING_ACCEPTANCE', 'CONFIRMED', 'REJECTED', 'CANCELLED', '']

/** Heure courante rafraîchie chaque minute (compte à rebours SLA, sans appel impur pendant le rendu). */
function useNow(intervalMs = 60_000) {
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    const id = setInterval(() => setNow(Date.now()), intervalMs)
    return () => clearInterval(id)
  }, [intervalMs])
  return now
}

/**
 * Demandes de réservation reçues (spec 05 US-COM-08) : les demandes en attente sont triées par échéance de réponse
 * (CA1), avec le détail du colis et le prix accepté par le client (CA2). Accepter attribue un numéro de suivi (CA3),
 * refuser exige un motif (CA4), l'acceptation en lot est possible (CA5). Sans réponse à l'échéance, la demande est
 * refusée automatiquement et rendue au client (US-ADM-06).
 */
export default function BookingRequestsPage() {
  const { t } = useTranslation()
  const { tenantId } = useTenant()
  const [status, setStatus] = useState('PENDING_ACCEPTANCE')
  const [page, setPage] = useState(0)
  const [selected, setSelected] = useState([])
  const [rejecting, setRejecting] = useState(null)
  const bookings = useCarrierBookings(tenantId, { status: status || undefined, page, size: 20 })
  const accept = useAcceptBooking(tenantId)
  const acceptAll = useAcceptBookings(tenantId, () => setSelected([]))
  const now = useNow()
  const pending = (bookings.data?.content ?? []).filter((b) => b.status === 'PENDING_ACCEPTANCE')
  const toggle = (id) => setSelected((s) => (s.includes(id) ? s.filter((x) => x !== id) : [...s, id]))
  const allSelected = pending.length > 0 && pending.every((b) => selected.includes(b.id))

  return (
    <>
      <PageHeader
        title={t('bookings.title')}
        subtitle={t('bookings.subtitle')}
        actions={selected.length > 0 && (
          <Button loading={acceptAll.isPending} onClick={() => acceptAll.mutate(selected)}>
            <CheckCheck className="size-4" aria-hidden />{t('bookings.acceptSelected', { count: selected.length })}
          </Button>
        )}
      />
      <Card>
        <FilterTabs
          className="mb-4"
          value={status}
          onChange={(v) => { setStatus(v); setPage(0); setSelected([]) }}
          options={STATUSES.map((s) => ({ value: s, label: s ? t(`status.booking.${s}`) : t('common.all') }))}
        />
        {bookings.isPending ? (
          <TableSkeleton />
        ) : bookings.isError ? (
          <ErrorState error={bookings.error} onRetry={bookings.refetch} />
        ) : bookings.data.content.length === 0 ? (
          <EmptyState message={t(status === 'PENDING_ACCEPTANCE' ? 'bookings.emptyPending' : 'bookings.empty')} />
        ) : (
          <>
            <Table
              minWidth={1080}
              columns={[
                {
                  label: pending.length > 0 && (
                    <input type="checkbox" aria-label={t('bookings.selectAll')} checked={allSelected}
                      onChange={() => setSelected(allSelected ? [] : pending.slice(0, 50).map((b) => b.id))} />
                  ),
                },
                { label: t('bookings.colRef') },
                { label: t('bookings.colRoute') },
                { label: t('bookings.colParcel') },
                { label: t('bookings.colPrice') },
                { label: t('bookings.colDue') },
                { label: t('common.status') },
                { label: t('common.actions'), end: true },
              ]}
            >
              {bookings.data.content.map((b) => (
                <tr key={b.id}>
                  <td>
                    {b.status === 'PENDING_ACCEPTANCE' && (
                      <input type="checkbox" aria-label={b.reference} checked={selected.includes(b.id)} onChange={() => toggle(b.id)} />
                    )}
                  </td>
                  <td>
                    <p className="font-mono text-[12.5px] font-semibold" dir="ltr">{b.reference}</p>
                    <p className="text-xs text-slate-500">{b.offerName} · {formatDate(b.createdAt, { dateStyle: 'short', timeStyle: 'short' })}</p>
                    {b.trackingNumber && <p className="font-mono text-xs text-emerald-700" dir="ltr">{b.trackingNumber}</p>}
                  </td>
                  <td className="text-[12.5px]">
                    <p><bdi>{b.originCity}</bdi> → <bdi className="font-semibold">{b.destinationCity}</bdi></p>
                    <p className="text-slate-500">{b.recipientName} · {t(`bookings.pickup.${b.pickupMode}`)}</p>
                  </td>
                  <td className="text-[12.5px] text-slate-600">
                    <bdi>{formatNumber(b.weightKg)} kg</bdi>
                    {b.lengthCm && <span dir="ltr"> · {formatNumber(b.lengthCm)}×{formatNumber(b.widthCm)}×{formatNumber(b.heightCm)} cm</span>}
                    <p className="text-slate-400">{b.contents}</p>
                  </td>
                  <td>
                    <p className="font-semibold tabular-nums">{formatMoney(b.totalAmount, b.currency)}</p>
                    {b.codAmount && <p className="text-xs text-amber-700">{t('bookings.cod', { amount: formatMoney(b.codAmount, b.currency) })}</p>}
                  </td>
                  <td><Due booking={b} now={now} /></td>
                  <td>
                    <StatusBadge domain="booking" value={b.status} />
                    {b.rejectionReason && <p className="mt-1 max-w-44 text-xs text-slate-500">{rejectionLabel(t, b.rejectionReason)}</p>}
                  </td>
                  <td className="text-end">
                    {b.status === 'PENDING_ACCEPTANCE' && (
                      <div className="flex justify-end gap-1">
                        <Button size="sm" loading={accept.isPending && accept.variables?.id === b.id} onClick={() => accept.mutate(b)}>
                          <Check className="size-3.5" aria-hidden />{t('common.accept')}
                        </Button>
                        <Button size="sm" variant="ghost" onClick={() => setRejecting(b)}><X className="size-3.5" aria-hidden />{t('common.refuse')}</Button>
                      </div>
                    )}
                  </td>
                </tr>
              ))}
            </Table>
            <Pager page={bookings.data.page} totalPages={bookings.data.totalPages} total={bookings.data.totalElements} onChange={setPage} />
          </>
        )}
      </Card>
      <RejectModal tenantId={tenantId} booking={rejecting} onClose={() => setRejecting(null)} />
    </>
  )
}

function Due({ booking, now }) {
  const { t } = useTranslation()
  if (booking.status !== 'PENDING_ACCEPTANCE' || !booking.acceptanceDueAt) return <span className="text-slate-400">—</span>
  const minutes = Math.floor((new Date(booking.acceptanceDueAt).getTime() - now) / 60_000)
  const urgent = minutes < 120
  return (
    <span className={cn('inline-flex items-center gap-1 text-[12.5px] font-semibold', minutes < 0 ? 'text-red-600' : urgent ? 'text-amber-700' : 'text-slate-600')}>
      <Clock className="size-3.5" aria-hidden />
      {minutes < 0 ? t('bookings.overdue') : t('bookings.dueIn', { hours: Math.floor(minutes / 60), minutes: minutes % 60 })}
    </span>
  )
}

function RejectModal({ booking, ...props }) {
  return booking ? <RejectForm booking={booking} {...props} /> : null
}

function RejectForm({ tenantId, booking, onClose }) {
  const { t } = useTranslation()
  const [reason, setReason] = useState(REJECTION_REASONS[0])
  const [comment, setComment] = useState('')
  const reject = useRejectBooking(tenantId, onClose)
  const invalid = reason === 'OTHER' && !comment.trim()
  return (
    <Modal open onClose={onClose} title={t('bookings.rejectTitle', { ref: booking.reference })}>
      <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); if (!invalid) reject.mutate({ booking, reason, comment: comment.trim() || null }) }}>
        <p className="text-[13px] text-slate-600">{t('bookings.rejectHint')}</p>
        <Field label={t('bookings.reasonLabel')}>
          <select className="input" value={reason} onChange={(e) => setReason(e.target.value)}>
            {REJECTION_REASONS.map((r) => <option key={r} value={r}>{t(`bookings.reason.${r}`)}</option>)}
          </select>
        </Field>
        <Field label={t('bookings.comment')} hint={reason === 'OTHER' ? t('common.required') : undefined}>
          <textarea className="input min-h-20" maxLength={500} value={comment} onChange={(e) => setComment(e.target.value)} required={reason === 'OTHER'} />
        </Field>
        <FormError error={reject.error} />
        <div className="-mx-6 -mb-5 flex justify-end gap-2 border-t border-line px-6 py-4">
          <Button variant="outline" onClick={onClose}>{t('common.cancel')}</Button>
          <Button type="submit" variant="danger" loading={reject.isPending} disabled={invalid}>{t('common.refuse')}</Button>
        </div>
      </form>
    </Modal>
  )
}
