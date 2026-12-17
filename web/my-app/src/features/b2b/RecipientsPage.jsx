import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Archive, Plus, Upload } from 'lucide-react'
import { PageHeader } from '@/components/ui/PageHeader'
import { Button } from '@/components/ui/Button'
import { Card } from '@/components/ui/Card'
import { Table } from '@/components/ui/Table'
import { Modal } from '@/components/ui/Modal'
import { Field } from '@/components/ui/Field'
import { FormError } from '@/components/ui/FormError'
import { ConfirmModal } from '@/components/ui/ConfirmModal'
import { Pager } from '@/components/ui/Pager'
import { SearchInput } from '@/components/ui/Toolbar'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { applyServerErrors } from '@/lib/formErrors'
import { useFieldError } from '@/lib/useFieldError'
import { useDebounce } from '@/lib/useDebounce'
import { CSV_MAX_CHARS, readFileAsText, useAddRecipient, useArchiveRecipient, useImportRecipients, useRecipients } from './api'
import { CsvPicker, ImportErrors } from './ImportReport'

/** RecipientRequest : nom et téléphone obligatoires (un destinataire doit être joignable par le livreur). */
const schema = z.object({
  label: z.string().trim().max(100).optional(),
  contactName: z.string().trim().min(1, 'validation.required').max(150),
  contactPhone: z.string().trim().regex(/^[+0-9 ().-]{6,30}$/, 'validation.phone'),
  line1: z.string().trim().min(1, 'validation.required').max(255),
  line2: z.string().trim().max(255).optional(),
  city: z.string().trim().min(1, 'validation.required').max(100),
  postalCode: z.string().trim().max(20).optional(),
  countryCode: z.string().regex(/^[A-Z]{2}$/, 'validation.required'),
})

/**
 * Carnet d'adresses partagé de l'organisation (US-B2B-03) : recherche, ajout unitaire (doublon refusé :
 * 409 DUPLICATE_RECIPIENT), import CSV avec rapport (créés / doublons / erreurs) et archivage.
 */
export default function RecipientsPage() {
  const { t } = useTranslation()
  const [search, setSearch] = useState('')
  const [page, setPage] = useState(0)
  const q = useDebounce(search)
  const recipients = useRecipients({ search: q || undefined, page, size: 20 })
  const [adding, setAdding] = useState(false)
  const [importing, setImporting] = useState(false)
  const [archiving, setArchiving] = useState(null)
  const archive = useArchiveRecipient()

  return (
    <>
      <PageHeader
        title={t('pro.recipients.title')}
        subtitle={t('pro.recipients.subtitle')}
        actions={
          <>
            <Button variant="outline" onClick={() => setImporting(true)}><Upload className="size-4" aria-hidden />{t('pro.recipients.import')}</Button>
            <Button onClick={() => setAdding(true)}><Plus className="size-4" aria-hidden />{t('pro.recipients.add')}</Button>
          </>
        }
      />
      <Card>
        <SearchInput className="mb-4 w-full sm:w-80" value={search} onChange={(v) => { setSearch(v); setPage(0) }} placeholder={t('pro.recipients.search')} />
        {recipients.isPending ? (
          <TableSkeleton />
        ) : recipients.isError ? (
          <ErrorState error={recipients.error} onRetry={recipients.refetch} />
        ) : recipients.data.content.length === 0 ? (
          <EmptyState message={t('pro.recipients.empty')} />
        ) : (
          <>
            <Table minWidth={760} columns={[{ label: t('pro.recipients.colName') }, { label: t('pro.recipients.colPhone') }, { label: t('pro.recipients.colAddress') }, { label: t('common.actions'), end: true }]}>
              {recipients.data.content.map((r) => (
                <tr key={r.id}>
                  <td><p className="font-semibold">{r.contactName}</p>{r.label && <p className="text-xs text-slate-500">{r.label}</p>}</td>
                  <td dir="ltr" className="text-start">{r.contactPhone}</td>
                  <td className="text-slate-600">{[r.line1, r.line2].filter(Boolean).join(', ')}<p className="text-xs text-slate-400">{[r.postalCode, r.city, r.countryCode].filter(Boolean).join(' ')}</p></td>
                  <td className="text-end"><Button size="sm" variant="ghost" onClick={() => setArchiving(r)}><Archive className="size-3.5" aria-hidden />{t('pro.recipients.archive')}</Button></td>
                </tr>
              ))}
            </Table>
            <Pager page={recipients.data.page} totalPages={recipients.data.totalPages} total={recipients.data.totalElements} onChange={setPage} />
          </>
        )}
      </Card>
      <AddRecipientModal open={adding} onClose={() => setAdding(false)} />
      <ImportRecipientsModal open={importing} onClose={() => setImporting(false)} />
      <ConfirmModal
        open={!!archiving}
        title={t('pro.recipients.archiveTitle', { name: archiving?.contactName ?? '' })}
        message={t('pro.recipients.archiveMessage')}
        loading={archive.isPending}
        onClose={() => setArchiving(null)}
        onConfirm={() => archive.mutate(archiving, { onSuccess: () => setArchiving(null) })}
      />
    </>
  )
}

function AddRecipientModal({ open, onClose }) {
  const { t } = useTranslation()
  const { register, handleSubmit, reset, setError, formState } = useForm({ resolver: zodResolver(schema) })
  const err = useFieldError(formState)
  const add = useAddRecipient(onClose)
  useEffect(() => {
    if (open) {
      reset({ label: '', contactName: '', contactPhone: '', line1: '', line2: '', city: '', postalCode: '', countryCode: 'MA' })
      add.reset()
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open])

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={t('pro.recipients.add')}
      footer={<><Button variant="outline" onClick={onClose}>{t('common.cancel')}</Button><Button type="submit" form="recipient-form" loading={add.isPending}>{t('common.save')}</Button></>}
    >
      <form id="recipient-form" noValidate className="grid gap-4 sm:grid-cols-2" onSubmit={handleSubmit((v) => add.mutate(v, { onError: (e) => applyServerErrors(e, setError) }))}>
        <Field label={t('pro.recipients.colName')} error={err('contactName')}><input className="input" {...register('contactName')} /></Field>
        <Field label={t('pro.recipients.colPhone')} error={err('contactPhone')}><input type="tel" className="input" dir="ltr" {...register('contactPhone')} /></Field>
        <Field label={t('pro.register.address')} error={err('line1')} className="sm:col-span-2"><input className="input" {...register('line1')} /></Field>
        <Field label={t('pro.recipients.line2')} error={err('line2')} className="sm:col-span-2"><input className="input" {...register('line2')} /></Field>
        <Field label={t('pro.register.city')} error={err('city')}><input className="input" {...register('city')} /></Field>
        <Field label={t('pro.register.postalCode')} error={err('postalCode')}><input className="input" dir="ltr" {...register('postalCode')} /></Field>
        <Field label={t('pro.recipients.label')} error={err('label')}><input className="input" {...register('label')} /></Field>
        <Field label={t('pro.recipients.country')} error={err('countryCode')}><input className="input uppercase" dir="ltr" maxLength={2} {...register('countryCode')} /></Field>
        <FormError error={add.error} className="sm:col-span-2" />
      </form>
    </Modal>
  )
}

/** Montée seulement quand elle est ouverte : chaque ouverture repart d'un état vierge. */
function ImportRecipientsModal(props) {
  return props.open ? <ImportRecipientsModalBody {...props} /> : null
}

function ImportRecipientsModalBody({ open, onClose }) {
  const { t } = useTranslation()
  const [file, setFile] = useState(null)
  const [fileError, setFileError] = useState(null)
  const [report, setReport] = useState(null)
  const run = useImportRecipients(setReport)

  const submit = async () => {
    setFileError(null)
    if (!file) return setFileError(t('pro.import.fileRequired'))
    const content = await readFileAsText(file)
    if (content.length > CSV_MAX_CHARS) return setFileError(t('errors.CSV_TOO_LARGE'))
    run.mutate({ fileName: file.name, content })
  }

  return (
    <Modal
      open={open}
      onClose={onClose}
      width="max-w-2xl"
      title={t('pro.recipients.import')}
      footer={report ? <Button onClick={onClose}>{t('common.close')}</Button> : (
        <><Button variant="outline" onClick={onClose}>{t('common.cancel')}</Button><Button loading={run.isPending} onClick={submit}>{t('pro.import.run')}</Button></>
      )}
    >
      {report ? (
        <div>
          <p className="text-sm">{t('pro.recipients.report', { total: report.totalRows, created: report.created, duplicates: report.duplicates, errors: report.errors.length })}</p>
          <ImportErrors errors={report.errors} />
        </div>
      ) : (
        <div className="grid gap-4">
          <p className="text-[13px] text-slate-600">{t('pro.recipients.importHint')}</p>
          <code className="block rounded-lg bg-canvas p-2 text-xs" dir="ltr">nom;telephone;adresse;complement;ville;code_postal;pays;libelle</code>
          <CsvPicker file={file} onChange={setFile} error={fileError} />
          <FormError error={run.error} />
        </div>
      )}
    </Modal>
  )
}
