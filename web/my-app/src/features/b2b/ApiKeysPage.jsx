import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Copy, KeyRound, Plus, TriangleAlert } from 'lucide-react'
import { PageHeader } from '@/components/ui/PageHeader'
import { Button } from '@/components/ui/Button'
import { Card } from '@/components/ui/Card'
import { Table } from '@/components/ui/Table'
import { Modal } from '@/components/ui/Modal'
import { Field } from '@/components/ui/Field'
import { FormError } from '@/components/ui/FormError'
import { ConfirmModal } from '@/components/ui/ConfirmModal'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { applyServerErrors } from '@/lib/formErrors'
import { useFieldError } from '@/lib/useFieldError'
import { formatDate, formatNumber } from '@/lib/format'
import { toast } from '@/stores/toastStore'
import { API_SCOPES, useApiKeys, useCreateApiKey, useRevokeApiKey } from './api'

const schema = z.object({
  name: z.string().trim().min(1, 'validation.required').max(100),
  scopes: z.array(z.enum(API_SCOPES)).min(1, 'validation.scopes'),
  expiresAt: z.string().optional(),
  rateLimitPerMinute: z.coerce.number().int().min(1).max(6000),
})

/**
 * Clés d'API de l'organisation (US-B2B-07, réservé au propriétaire) : création avec portées, quota par minute
 * et expiration ; la valeur secrète n'est affichée QU'UNE fois (le serveur n'en garde que l'empreinte) ;
 * révocation immédiate ; suivi du nombre d'appels et de la dernière utilisation.
 */
export default function ApiKeysPage() {
  const { t } = useTranslation()
  const keys = useApiKeys()
  const [creating, setCreating] = useState(false)
  const [secret, setSecret] = useState(null)
  const [revoking, setRevoking] = useState(null)
  const revoke = useRevokeApiKey()

  return (
    <>
      <PageHeader
        title={t('pro.apiKeys.title')}
        subtitle={t('pro.apiKeys.subtitle')}
        actions={<Button onClick={() => setCreating(true)}><Plus className="size-4" aria-hidden />{t('pro.apiKeys.create')}</Button>}
      />
      <Card>
        {keys.isPending ? (
          <TableSkeleton />
        ) : keys.isError ? (
          <ErrorState error={keys.error} onRetry={keys.refetch} />
        ) : keys.data.length === 0 ? (
          <EmptyState message={t('pro.apiKeys.empty')} />
        ) : (
          <Table minWidth={900} columns={[{ label: t('pro.apiKeys.colName') }, { label: t('pro.apiKeys.colScopes') }, { label: t('pro.apiKeys.colUsage') }, { label: t('common.status') }, { label: t('common.actions'), end: true }]}>
            {keys.data.map((k) => (
              <tr key={k.id}>
                <td><p className="font-semibold">{k.name}</p><p className="font-mono text-xs text-slate-500" dir="ltr">{k.keyPrefix}…</p></td>
                <td><div className="flex flex-wrap gap-1">{k.scopes.map((s) => <code key={s} className="rounded bg-canvas px-1.5 py-0.5 text-[11px]">{s}</code>)}</div></td>
                <td className="text-[12.5px] text-slate-600">
                  {t('pro.apiKeys.calls', { count: k.callCount, n: formatNumber(k.callCount) })} · {t('pro.apiKeys.perMinute', { n: k.rateLimitPerMinute })}
                  <p className="text-xs text-slate-400">{k.lastUsedAt ? t('pro.apiKeys.lastUsed', { date: formatDate(k.lastUsedAt, { dateStyle: 'medium', timeStyle: 'short' }) }) : t('pro.apiKeys.neverUsed')}</p>
                </td>
                <td>
                  <StatusBadge domain="apiKey" value={k.status} />
                  {k.expiresAt && <p className="mt-1 text-xs text-slate-500">{t('pro.apiKeys.expires', { date: formatDate(k.expiresAt) })}</p>}
                </td>
                <td className="text-end">{k.status === 'ACTIVE' && <Button size="sm" variant="ghost" onClick={() => setRevoking(k)}>{t('pro.apiKeys.revoke')}</Button>}</td>
              </tr>
            ))}
          </Table>
        )}
      </Card>
      <Card className="mt-5" title={t('pro.apiKeys.docTitle')}>
        <p className="text-[13px] text-slate-600">{t('pro.apiKeys.docText')}</p>
        <pre className="mt-3 overflow-x-auto rounded-lg bg-navy p-3 text-xs text-slate-200" dir="ltr">{`curl -X POST https://api.logisphere.ma/api/v1/integration/shipment-requests \\
  -H "X-Api-Key: lsk_xxxxxxxx_…" -H "Idempotency-Key: 7c1f…" \\
  -H "Content-Type: application/json" \\
  -d '{"orderReference":"CMD-1001","recipientName":"Amina","recipientPhone":"+212661234567","addressLine1":"12 bd Zerktouni","city":"Casablanca","countryCode":"MA","weightKg":2.5,"contents":"Vêtements","codAmount":450}'`}</pre>
      </Card>

      <CreateKeyModal open={creating} onClose={() => setCreating(false)} onCreated={(r) => { setCreating(false); setSecret(r) }} />
      <SecretModal created={secret} onClose={() => setSecret(null)} />
      <ConfirmModal
        open={!!revoking}
        title={t('pro.apiKeys.revokeTitle', { name: revoking?.name ?? '' })}
        message={t('pro.apiKeys.revokeMessage')}
        loading={revoke.isPending}
        error={revoke.error}
        onClose={() => { setRevoking(null); revoke.reset() }}
        onConfirm={() => revoke.mutate(revoking, { onSuccess: () => setRevoking(null) })}
      />
    </>
  )
}

function CreateKeyModal({ open, onClose, onCreated }) {
  const { t } = useTranslation()
  const { register, handleSubmit, reset, setError, formState } = useForm({ resolver: zodResolver(schema) })
  const err = useFieldError(formState)
  const create = useCreateApiKey(onCreated)
  // Date minimale d'expiration (aujourd'hui), figée au montage de la fenêtre.
  const [today] = useState(() => new Date().toLocaleDateString('sv-SE'))
  useEffect(() => {
    if (open) { reset({ name: '', scopes: ['quotes:read', 'bookings:write', 'tracking:read'], expiresAt: '', rateLimitPerMinute: 120 }); create.reset() }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open])

  const submit = (v) =>
    create.mutate(
      // Date d'expiration : fin de journée locale, envoyée en ISO (Instant côté serveur).
      { ...v, expiresAt: v.expiresAt ? new Date(`${v.expiresAt}T23:59:59`).toISOString() : null },
      { onError: (e) => applyServerErrors(e, setError) },
    )

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={t('pro.apiKeys.create')}
      footer={<><Button variant="outline" onClick={onClose}>{t('common.cancel')}</Button><Button type="submit" form="api-key-form" loading={create.isPending}>{t('pro.apiKeys.create')}</Button></>}
    >
      <form id="api-key-form" noValidate className="grid gap-4" onSubmit={handleSubmit(submit)}>
        <Field label={t('pro.apiKeys.colName')} error={err('name')}><input className="input" placeholder={t('pro.apiKeys.namePlaceholder')} {...register('name')} /></Field>
        <fieldset>
          <legend className="mb-1.5 text-[13px] font-semibold">{t('pro.apiKeys.colScopes')}</legend>
          {API_SCOPES.map((s) => (
            <label key={s} className="flex items-center gap-2 py-1 text-sm">
              <input type="checkbox" value={s} {...register('scopes')} />
              <code className="text-xs">{s}</code><span className="text-slate-500">— {t(`pro.apiKeys.scope.${s.replace(':', '_')}`)}</span>
            </label>
          ))}
          {err('scopes') && <p className="text-xs text-red-600">{err('scopes')}</p>}
        </fieldset>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label={t('pro.apiKeys.rateLimit')} error={err('rateLimitPerMinute')}><input type="number" min={1} max={6000} className="input" {...register('rateLimitPerMinute')} /></Field>
          <Field label={t('pro.apiKeys.expiry')} error={err('expiresAt')} hint={t('pro.apiKeys.expiryHint')}><input type="date" className="input" min={today} {...register('expiresAt')} /></Field>
        </div>
        <FormError error={create.error} />
      </form>
    </Modal>
  )
}

/** Affichage unique du secret : copie possible, impossible de le revoir ensuite (US-B2B-07 CA2). */
function SecretModal({ created, onClose }) {
  const { t } = useTranslation()
  return (
    <Modal open={!!created} onClose={onClose} title={t('pro.apiKeys.secretTitle')} footer={<Button onClick={onClose}>{t('pro.apiKeys.secretDone')}</Button>}>
      <p className="flex items-start gap-2 rounded-lg bg-amber-50 p-3 text-sm text-amber-800"><TriangleAlert className="mt-0.5 size-4 shrink-0" aria-hidden />{t('pro.apiKeys.secretWarning')}</p>
      <div className="mt-4 flex items-center gap-2">
        <KeyRound className="size-4 shrink-0 text-slate-400" aria-hidden />
        <code className="flex-1 break-all rounded-lg bg-canvas p-2 text-xs" dir="ltr">{created?.secret}</code>
        <Button size="sm" variant="outline" onClick={() => navigator.clipboard?.writeText(created.secret).then(() => toast.success(t('pro.apiKeys.copied')))}>
          <Copy className="size-3.5" aria-hidden />{t('pro.apiKeys.copy')}
        </Button>
      </div>
    </Modal>
  )
}
