import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { Copy, ExternalLink, ShieldCheck } from 'lucide-react'
import { customerTrackingApi } from '@/api/endpoints'
import { Button } from '@/components/ui/Button'
import { Card } from '@/components/ui/Card'
import { ConfirmModal } from '@/components/ui/ConfirmModal'
import { ErrorState, TableSkeleton } from '@/components/ui/States'
import { formatDate } from '@/lib/format'

export default function GuestLinkCard({ scope, bookingId }) {
  const { t } = useTranslation()
  const client = useQueryClient()
  const key = ['guest-link-management', ...scope, bookingId]
  const query = useQuery({ queryKey: key, queryFn: () => customerTrackingApi.guestLink(bookingId), gcTime: 0, retry: false })
  const [confirm, setConfirm] = useState(false)
  const [copied, setCopied] = useState(false)
  const [show, setShow] = useState(false)
  const revoke = useMutation({ mutationFn: () => customerTrackingApi.revokeGuestLink(bookingId), gcTime: 0,
    onSuccess: data => { client.setQueryData(key, data); client.invalidateQueries({ queryKey: key }); setConfirm(false); setCopied(false); setShow(false) }, })
  const link = query.data
  const copy = async () => {
    try { await navigator.clipboard.writeText(new URL(link.url, window.location.origin).href); setCopied(true) }
    catch { setShow(true) }
  }
  return <Card>
    <div className="flex items-start gap-3"><ShieldCheck className="mt-0.5 size-5 shrink-0 text-brand" aria-hidden /><div className="min-w-0 flex-1"><h2 className="font-bold">{t('guestTracking.manageTitle')}</h2><p className="mt-1 text-sm text-slate-600">{t('guestTracking.manageIntro')}</p></div></div>
    {query.isPending ? <TableSkeleton rows={1} /> : query.isError ? <ErrorState error={query.error} onRetry={query.refetch} /> : <div className="mt-4 space-y-3">
      <p className="text-sm font-semibold" role="status">{link.revoked ? t('guestTracking.revoked') : link.active ? t('guestTracking.active') : t('guestTracking.expired')}</p>
      {link.expiresAt && <p className="text-sm text-slate-500">{t('guestTracking.expiresAt', { date: formatDate(link.expiresAt, { dateStyle: 'medium', timeStyle: 'short' }, Intl.DateTimeFormat().resolvedOptions().timeZone) })}</p>}
      {link.active && link.url && <><div className="flex flex-wrap gap-2"><Button variant="outline" size="sm" onClick={copy}><Copy className="size-4" aria-hidden />{t(copied ? 'guestTracking.copied' : 'guestTracking.copy')}</Button><Link className="inline-flex items-center gap-2 rounded-lg border border-line px-3 py-2 text-sm font-semibold text-brand hover:bg-slate-50" to={`/marketplace/guest-tracking${new URL(link.url, window.location.origin).hash}`}><ExternalLink className="size-4" aria-hidden />{t('guestTracking.preview')}</Link><Button variant="danger" size="sm" onClick={() => setConfirm(true)}>{t('guestTracking.revoke')}</Button></div>
        {show && <input type="text" aria-label={t('guestTracking.manageTitle')} className="input w-full font-mono" dir="ltr" readOnly value={new URL(link.url, window.location.origin).href} onFocus={e => e.target.select()} />}</>}
    </div>}
    <ConfirmModal open={confirm} title={t('guestTracking.revoke')} message={t('guestTracking.revokeConfirm')} confirmLabel={t('guestTracking.revoke')} loading={revoke.isPending} error={revoke.error} onClose={() => { if (!revoke.isPending) { setConfirm(false); revoke.reset() } }} onConfirm={() => revoke.mutate()} />
  </Card>
}
