import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { useTranslation } from 'react-i18next'
import { CalendarCheck, Download, FileDown, Plus, Truck, Upload, X } from 'lucide-react'
import { PageHeader } from '@/components/ui/PageHeader'
import { Button } from '@/components/ui/Button'
import { Card } from '@/components/ui/Card'
import { Table } from '@/components/ui/Table'
import { Modal } from '@/components/ui/Modal'
import { Field } from '@/components/ui/Field'
import { FormError } from '@/components/ui/FormError'
import { ConfirmModal } from '@/components/ui/ConfirmModal'
import { Pager } from '@/components/ui/Pager'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { FilterTabs, SearchInput } from '@/components/ui/Toolbar'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { b2bApi } from '@/api/endpoints'
import { errorMessage } from '@/lib/errorMessage'
import { formatDate, formatMoney, formatNumber } from '@/lib/format'
import { useDebounce } from '@/lib/useDebounce'
import { toast } from '@/stores/toastStore'
import { CSV_MAX_CHARS, readFileAsText, useBatches, useBookings, useCancelBooking, useCancelRequest, useImportShipments, usePublishedCarriers, useShipmentRequests } from './api'
import { CsvPicker, ImportErrors } from './ImportReport'
import { NewShipmentModal } from './NewShipmentModal'
import { BookModal } from './BookModal'
import { rejectionLabel } from '@/features/bookings/api'
import { CHOSEN_CARRIER_KEY, readChosenCarrier } from '@/features/catalog/api'

/** Lance un téléchargement et affiche l'erreur éventuelle (le fichier vient du serveur, jamais généré ici). */
const download = (fn) => fn().catch((e) => toast.error(errorMessage(e)))

/**
 * Expéditions du client professionnel (US-B2B-04) : import CSV en masse (modèle téléchargeable,
 * stratégie transporteur, rapport d'erreurs), historique des lots et demandes d'expédition créées
 * (CSV ou API), annulables tant qu'elles ne sont pas réservées. Une demande READY se réserve chez une offre comparée
 * (prix TTC garanti) ; l'onglet « Réservations » suit l'acceptation par le transporteur et le numéro de suivi.
 */
export default function ShipmentsPage() {
  const { t } = useTranslation()
  const [params, setParams] = useSearchParams()
  const [tab, setTab] = useState(params.get('tab') ?? 'requests')
  // Transporteur choisi sur la marketplace (bouton « Choisir ») : présélectionné à la réservation.
  const [chosen, setChosen] = useState(readChosenCarrier)
  // Fenêtres ouvrables par lien (accès rapide du tableau de bord) : ?import=1 ou ?new=1.
  const importing = params.get('import') === '1'
  const creating = params.get('new') === '1'
  const setImporting = (on) => setParams(on ? { import: '1' } : {}, { replace: true })
  const setCreating = (on) => setParams(on ? { new: '1' } : {}, { replace: true })

  return (
    <>
      <PageHeader
        title={t('pro.shipments.title')}
        subtitle={t('pro.shipments.subtitle')}
        actions={
          <>
            <Button variant="outline" onClick={() => download(b2bApi.downloadTemplate)}><FileDown className="size-4" aria-hidden />{t('pro.shipments.template')}</Button>
            <Button variant="outline" onClick={() => setImporting(true)}><Upload className="size-4" aria-hidden />{t('pro.shipments.import')}</Button>
            <Button onClick={() => setCreating(true)}><Plus className="size-4" aria-hidden />{t('pro.newShipment.button')}</Button>
          </>
        }
      />
      <FilterTabs
        className="mb-4"
        value={tab}
        onChange={setTab}
        options={[
          { value: 'requests', label: t('pro.shipments.tabRequests') },
          { value: 'bookings', label: t('pro.shipments.tabBookings') },
          { value: 'batches', label: t('pro.shipments.tabBatches') },
        ]}
      />
      {chosen && tab === 'requests' && (
        <div className="mb-4 flex items-center gap-3 rounded-xl border border-orange-200 bg-orange-50/60 px-4 py-3 text-[13px]">
          <Truck className="size-4 text-brand" aria-hidden />
          <p>{t('pro.book.chosen', { name: chosen.displayName, offer: chosen.offerName ?? '' })}</p>
          <button type="button" className="ms-auto rounded p-1 text-slate-500 hover:text-ink" aria-label={t('common.close')}
            onClick={() => { sessionStorage.removeItem(CHOSEN_CARRIER_KEY); setChosen(null) }}>
            <X className="size-4" aria-hidden />
          </button>
        </div>
      )}
      {tab === 'requests' ? <RequestsTable onBooked={() => setChosen(null)} /> : tab === 'bookings' ? <BookingsTable /> : <BatchesTable />}
      <ImportModal open={importing} onClose={() => setImporting(false)} onDone={() => setTab('batches')} />
      <NewShipmentModal open={creating} onClose={() => { setCreating(false); setTab('requests') }} />
    </>
  )
}

function RequestsTable({ onBooked }) {
  const { t } = useTranslation()
  const [selected, setSelected] = useState([])
  const [booking, setBooking] = useState(null)
  const toggle = (r) => setSelected((s) => (s.some((x) => x.id === r.id) ? s.filter((x) => x.id !== r.id) : [...s, r]))
  const [status, setStatus] = useState('')
  const [search, setSearch] = useState('')
  const [page, setPage] = useState(0)
  const q = useDebounce(search)
  const requests = useShipmentRequests({ status: status || undefined, search: q || undefined, page, size: 20 })
  const [cancelling, setCancelling] = useState(null)
  const cancel = useCancelRequest()

  return (
    <Card>
      <div className="mb-4 flex flex-wrap items-center gap-3">
        <FilterTabs
          value={status}
          onChange={(v) => { setStatus(v); setPage(0) }}
          options={[{ value: '', label: t('common.all') }, ...['READY', 'BOOKED', 'CANCELLED'].map((s) => ({ value: s, label: t(`status.shipmentRequest.${s}`) }))]}
        />
        <SearchInput className="ms-auto w-full sm:w-72" value={search} onChange={(v) => { setSearch(v); setPage(0) }} placeholder={t('pro.shipments.search')} />
        {selected.length > 0 && (
          <Button onClick={() => setBooking(selected)}><CalendarCheck className="size-4" aria-hidden />{t('pro.book.selected', { count: selected.length })}</Button>
        )}
      </div>
      {requests.isPending ? (
        <TableSkeleton />
      ) : requests.isError ? (
        <ErrorState error={requests.error} onRetry={requests.refetch} />
      ) : requests.data.content.length === 0 ? (
        <EmptyState message={t('pro.shipments.empty')} />
      ) : (
        <>
          <Table
            minWidth={980}
            columns={[
              { label: '' },
              { label: t('pro.shipments.colRef') },
              { label: t('pro.shipments.colRecipient') },
              { label: t('pro.shipments.colParcel') },
              { label: t('pro.shipments.colCod') },
              { label: t('pro.shipments.colSource') },
              { label: t('common.status') },
              { label: t('common.actions'), end: true },
            ]}
          >
            {requests.data.content.map((r) => (
              <tr key={r.id}>
                <td>
                  {r.status === 'READY' && (
                    <input type="checkbox" aria-label={r.orderReference} checked={selected.some((x) => x.id === r.id)} onChange={() => toggle(r)} />
                  )}
                </td>
                <td><p className="font-mono text-[12.5px] font-semibold" dir="ltr">{r.orderReference}</p><p className="text-xs text-slate-500">{formatDate(r.createdAt)}</p></td>
                <td><p className="font-semibold">{r.recipientName}</p><p className="text-xs text-slate-500"><bdi>{r.city}</bdi> · <span dir="ltr">{r.recipientPhone}</span></p></td>
                <td className="text-slate-600"><bdi>{formatNumber(r.weightKg)} kg</bdi><p className="text-xs text-slate-400">{r.contents}</p></td>
                <td>{r.codAmount ? formatMoney(r.codAmount, r.currency) : '—'}</td>
                <td className="text-xs font-semibold text-slate-500">{t(`status.shipmentSource.${r.source}`)}</td>
                <td><StatusBadge domain="shipmentRequest" value={r.status} /></td>
                <td className="text-end">
                  {r.status === 'READY' && (
                    <div className="flex justify-end gap-1">
                      <Button size="sm" onClick={() => setBooking([r])}><CalendarCheck className="size-3.5" aria-hidden />{t('pro.book.button')}</Button>
                      <Button size="sm" variant="ghost" onClick={() => setCancelling(r)}>{t('common.cancel')}</Button>
                    </div>
                  )}
                </td>
              </tr>
            ))}
          </Table>
          <Pager page={requests.data.page} totalPages={requests.data.totalPages} total={requests.data.totalElements} onChange={setPage} />
        </>
      )}
      <ConfirmModal
        open={!!cancelling}
        title={t('pro.shipments.cancelTitle', { ref: cancelling?.orderReference ?? '' })}
        message={t('pro.shipments.cancelMessage')}
        loading={cancel.isPending}
        error={cancel.error}
        onClose={() => { setCancelling(null); cancel.reset() }}
        onConfirm={() => cancel.mutate(cancelling, { onSuccess: () => setCancelling(null) })}
      />
      <BookModal
        requests={booking}
        onClose={() => {
          setBooking(null)
          setSelected([])
          if (!readChosenCarrier()) onBooked?.()
        }}
      />
    </Card>
  )
}

/** Réservations de l'organisation : statut, transporteur, prix garanti, numéro de suivi ; annulables avant confirmation. */
function BusinessShipmentBadge({ booking }) {
  const { t } = useTranslation()
  const state = useQuery({
    queryKey: ['b2b', 'shipment-status', booking.id],
    queryFn: () => b2bApi.shipmentStatus(booking.id),
    refetchInterval: 30_000,
    enabled: booking.status === 'CONFIRMED' && Boolean(booking.trackingNumber),
  })
  if (state.isError) return <p className="mt-1 text-xs text-slate-500">{t('directDelivery.statusUnavailable')}</p>
  if (!state.data?.shipmentStatus) return null
  return <div className="mt-1"><StatusBadge domain="shipment" value={state.data.shipmentStatus} /></div>
}

function BookingsTable() {
  const { t } = useTranslation()
  const [status, setStatus] = useState('')
  const [page, setPage] = useState(0)
  const bookings = useBookings({ status: status || undefined, page, size: 20 })
  const [cancelling, setCancelling] = useState(null)
  const cancel = useCancelBooking()
  const [downloading, setDownloading] = useState(null)
  const downloadLabel = async (booking) => {
    setDownloading(booking.id)
    try {
      await b2bApi.downloadLabel(booking)
    } catch {
      toast.error(t('pro.bookings.labelUnavailable'))
    } finally {
      setDownloading(null)
    }
  }
  return (
    <Card>
      <FilterTabs
        className="mb-4"
        value={status}
        onChange={(v) => { setStatus(v); setPage(0) }}
        options={[{ value: '', label: t('common.all') }, ...['PENDING_ACCEPTANCE', 'PENDING_PAYMENT', 'CONFIRMED', 'REJECTED', 'CANCELLED'].map((s) => ({ value: s, label: t(`status.booking.${s}`) }))]}
      />
      {bookings.isPending ? (
        <TableSkeleton />
      ) : bookings.isError ? (
        <ErrorState error={bookings.error} onRetry={bookings.refetch} />
      ) : bookings.data.content.length === 0 ? (
        <EmptyState message={t('pro.bookings.empty')} />
      ) : (
        <>
          <Table
            minWidth={980}
            columns={[
              { label: t('pro.bookings.colRef') },
              { label: t('pro.bookings.colCarrier') },
              { label: t('pro.bookings.colRoute') },
              { label: t('pro.bookings.colAmount') },
              { label: t('pro.bookings.colTracking') },
              { label: t('common.status') },
              { label: t('common.actions'), end: true },
            ]}
          >
            {bookings.data.content.map((b) => (
              <tr key={b.id}>
                <td>
                  <p className="font-mono text-[12.5px] font-semibold" dir="ltr">{b.reference}</p>
                  <p className="text-xs text-slate-500">{b.orderReference} · {formatDate(b.createdAt)}</p>
                </td>
                <td><p className="font-semibold">{b.carrierName}</p><p className="text-xs text-slate-500">{b.offerName}</p></td>
                <td className="text-[12.5px]"><bdi>{b.originCity}</bdi> → <bdi>{b.destinationCity}</bdi><p className="text-slate-500">{b.recipientName}</p></td>
                <td className="tabular-nums">{formatMoney(b.totalAmount, b.currency)}<p className="text-xs text-slate-500">{t(`pro.book.paymentMode.${b.paymentMode}`)}</p></td>
                <td className="font-mono text-[12.5px]" dir="ltr">{b.status === 'CONFIRMED' && b.trackingNumber
                  ? <Link className="font-semibold text-brand underline-offset-4 hover:underline" to={`/pro/shipments/${b.id}`} aria-label={`${t('customerTracking.history')} ${b.trackingNumber}`}>{b.trackingNumber}</Link>
                  : b.trackingNumber ?? '-'}</td>
                <td>
                  <StatusBadge domain="booking" value={b.status} />
                  <BusinessShipmentBadge booking={b} />
                  {b.status === 'PENDING_ACCEPTANCE' && b.acceptanceDueAt && (
                    <p className="mt-1 text-xs text-slate-500">{t('pro.bookings.answerBy', { date: formatDate(b.acceptanceDueAt, { dateStyle: 'short', timeStyle: 'short' }) })}</p>
                  )}
                  {b.rejectionReason && <p className="mt-1 max-w-44 text-xs text-slate-500">{rejectionLabel(t, b.rejectionReason)}</p>}
                </td>
                <td className="text-end">
                    {b.status === 'CONFIRMED' && b.trackingNumber && b.pickupMode === 'HOME_PICKUP' && (
                      <Button size="sm" variant="outline" disabled={downloading !== null} loading={downloading === b.id}
                        onClick={() => downloadLabel(b)}><FileDown className="size-3.5" aria-hidden />{t('pro.bookings.downloadLabel')}</Button>
                    )}
                  {['QUOTED', 'PENDING_PAYMENT', 'PENDING_ACCEPTANCE'].includes(b.status) && (
                    <Button size="sm" variant="ghost" onClick={() => setCancelling(b)}>{t('common.cancel')}</Button>
                  )}
                </td>
              </tr>
            ))}
          </Table>
          <Pager page={bookings.data.page} totalPages={bookings.data.totalPages} total={bookings.data.totalElements} onChange={setPage} />
        </>
      )}
      <ConfirmModal
        open={!!cancelling}
        title={t('pro.bookings.cancelTitle', { ref: cancelling?.reference ?? '' })}
        message={t('pro.bookings.cancelMessage')}
        loading={cancel.isPending}
        error={cancel.error}
        onClose={() => { setCancelling(null); cancel.reset() }}
        onConfirm={() => cancel.mutate(cancelling, { onSuccess: () => setCancelling(null) })}
      />
    </Card>
  )
}

function BatchesTable() {
  const { t } = useTranslation()
  const [page, setPage] = useState(0)
  const batches = useBatches({ page, size: 20 })
  return (
    <Card>
      {batches.isPending ? (
        <TableSkeleton />
      ) : batches.isError ? (
        <ErrorState error={batches.error} onRetry={batches.refetch} />
      ) : batches.data.content.length === 0 ? (
        <EmptyState message={t('pro.shipments.noBatch')} />
      ) : (
        <>
          <Table
            minWidth={860}
            columns={[
              { label: t('pro.shipments.colFile') },
              { label: t('pro.shipments.colStrategy') },
              { label: t('pro.shipments.colRows') },
              { label: t('common.status') },
              { label: t('common.actions'), end: true },
            ]}
          >
            {batches.data.content.map((b) => (
              <tr key={b.id}>
                <td><p className="font-semibold" dir="ltr">{b.fileName ?? '—'}</p><p className="text-xs text-slate-500">{formatDate(b.createdAt, { dateStyle: 'medium', timeStyle: 'short' })}</p></td>
                <td className="text-slate-600">{t(`status.carrierStrategy.${b.carrierStrategy}`)}</td>
                <td className="text-[12.5px]">{t('pro.shipments.rows', { total: b.totalRows, created: b.createdRows, duplicates: b.duplicateRows, errors: b.errorRows })}</td>
                <td><StatusBadge domain="importBatch" value={b.status} /></td>
                <td className="text-end">
                  {b.errorRows > 0 && (
                    <Button size="sm" variant="outline" onClick={() => download(() => b2bApi.downloadErrors(b.id))}><Download className="size-3.5" aria-hidden />{t('pro.shipments.errorReport')}</Button>
                  )}
                </td>
              </tr>
            ))}
          </Table>
          <Pager page={batches.data.page} totalPages={batches.data.totalPages} total={batches.data.totalElements} onChange={setPage} />
        </>
      )}
    </Card>
  )
}

/** Fenêtre d'import : fichier, stratégie (moins cher / transporteur imposé), puis rapport du lot. */
/** Montée seulement quand elle est ouverte : chaque ouverture repart d'un état vierge. */
function ImportModal(props) {
  return props.open ? <ImportModalBody {...props} /> : null
}

function ImportModalBody({ open, onClose, onDone }) {
  const { t } = useTranslation()
  const [file, setFile] = useState(null)
  const [fileError, setFileError] = useState(null)
  const [strategy, setStrategy] = useState('CHEAPEST')
  const [carrier, setCarrier] = useState('')
  const [result, setResult] = useState(null)
  const carriers = usePublishedCarriers(open && strategy === 'FIXED_CARRIER')
  const run = useImportShipments((batch) => {
    setResult(batch)
    onDone?.()
  })

  const submit = async () => {
    setFileError(null)
    if (!file) return setFileError(t('pro.import.fileRequired'))
    if (strategy === 'FIXED_CARRIER' && !carrier) return setFileError(t('pro.import.carrierRequired'))
    const content = await readFileAsText(file)
    if (content.length > CSV_MAX_CHARS) return setFileError(t('errors.CSV_TOO_LARGE'))
    run.mutate({ fileName: file.name, content, carrierStrategy: strategy, carrierTenantId: strategy === 'FIXED_CARRIER' ? carrier : null })
  }

  return (
    <Modal
      open={open}
      onClose={onClose}
      width="max-w-2xl"
      title={t('pro.import.shipmentsTitle')}
      footer={
        result ? (
          <Button onClick={onClose}>{t('common.close')}</Button>
        ) : (
          <>
            <Button variant="outline" onClick={onClose}>{t('common.cancel')}</Button>
            <Button loading={run.isPending} onClick={submit}><Upload className="size-4" aria-hidden />{t('pro.import.run')}</Button>
          </>
        )
      }
    >
      {result ? (
        <div>
          <div className="flex items-center gap-3">
            <StatusBadge domain="importBatch" value={result.status} />
            <p className="text-sm">{t('pro.shipments.rows', { total: result.totalRows, created: result.createdRows, duplicates: result.duplicateRows, errors: result.errorRows })}</p>
          </div>
          <ImportErrors errors={result.errors} />
          {result.errorRows > 0 && (
            <Button size="sm" variant="outline" className="mt-3" onClick={() => download(() => b2bApi.downloadErrors(result.id))}>
              <Download className="size-3.5" aria-hidden />{t('pro.shipments.errorReport')}
            </Button>
          )}
        </div>
      ) : (
        <div className="grid gap-4">
          <p className="text-[13px] text-slate-600">{t('pro.import.shipmentsHint')}</p>
          <CsvPicker file={file} onChange={setFile} error={fileError} />
          <Field label={t('pro.import.strategy')}>
            <select className="input" value={strategy} onChange={(e) => setStrategy(e.target.value)}>
              {['CHEAPEST', 'FIXED_CARRIER'].map((s) => <option key={s} value={s}>{t(`status.carrierStrategy.${s}`)}</option>)}
            </select>
          </Field>
          {strategy === 'FIXED_CARRIER' && (
            <Field label={t('pro.import.carrier')}>
              <select className="input" value={carrier} onChange={(e) => setCarrier(e.target.value)} disabled={carriers.isPending}>
                <option value="">{t('pro.import.chooseCarrier')}</option>
                {(carriers.data ?? []).map((c) => <option key={c.tenantId} value={c.tenantId}>{c.displayName || c.legalName}</option>)}
              </select>
            </Field>
          )}
          <FormError error={run.error} />
        </div>
      )}
    </Modal>
  )
}
