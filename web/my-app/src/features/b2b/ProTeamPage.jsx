import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Plus } from 'lucide-react'
import { PageHeader } from '@/components/ui/PageHeader'
import { Button } from '@/components/ui/Button'
import { Card } from '@/components/ui/Card'
import { Table } from '@/components/ui/Table'
import { Avatar } from '@/components/ui/Avatar'
import { Modal } from '@/components/ui/Modal'
import { Field } from '@/components/ui/Field'
import { FormError } from '@/components/ui/FormError'
import { ConfirmModal } from '@/components/ui/ConfirmModal'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { applyServerErrors } from '@/lib/formErrors'
import { useFieldError } from '@/lib/useFieldError'
import { formatDate } from '@/lib/format'
import { useAuthStore } from '@/stores/authStore'
import { useChangeMemberRole, useInviteMember, useMembers, useRemoveMember } from './api'
import { useIsOwner } from './ProLayout'

const inviteSchema = z.object({ email: z.email('validation.email'), locale: z.enum(['fr', 'ar', 'en']) })

/**
 * Membres de l'organisation cliente (US-B2B-02). Tout membre voit l'équipe ; seul le propriétaire (OWNER)
 * invite, change un rôle OWNER / MEMBER ou retire un membre. Le serveur refuse le retrait ou la
 * rétrogradation du dernier propriétaire (422 LAST_OWNER) ; un membre retiré perd l'accès immédiatement.
 */
export default function ProTeamPage() {
  const { t } = useTranslation()
  const owner = useIsOwner()
  const me = useAuthStore((s) => s.user)
  const members = useMembers()
  const [inviting, setInviting] = useState(false)
  const [removing, setRemoving] = useState(null)
  const changeRole = useChangeMemberRole()
  const remove = useRemoveMember()

  return (
    <>
      <PageHeader
        title={t('pro.team.title')}
        subtitle={owner ? t('pro.team.subtitleOwner') : t('pro.team.subtitleMember')}
        actions={owner && <Button onClick={() => setInviting(true)}><Plus className="size-4" aria-hidden />{t('pro.team.invite')}</Button>}
      />
      <Card>
        {members.isPending ? (
          <TableSkeleton />
        ) : members.isError ? (
          <ErrorState error={members.error} onRetry={members.refetch} />
        ) : members.data.length === 0 ? (
          <EmptyState message={t('pro.team.empty')} />
        ) : (
          <Table minWidth={760} columns={[{ label: t('team.colMember') }, { label: t('team.colRole') }, { label: t('common.status') }, ...(owner ? [{ label: t('common.actions'), end: true }] : [])]}>
            {members.data.map((m) => {
              const self = m.userId === me?.id
              const removed = m.membershipStatus === 'REMOVED'
              return (
                <tr key={m.customerId} className={removed ? 'opacity-60' : undefined}>
                  <td>
                    <div className="flex items-center gap-3">
                      <Avatar name={m.fullName} />
                      <div>
                        <p className="font-semibold">{m.fullName}{self && <span className="ms-1 text-xs text-slate-400">({t('team.you')})</span>}</p>
                        <p className="text-xs text-slate-500" dir="ltr">{m.email}</p>
                      </div>
                    </div>
                  </td>
                  <td>
                    {owner && !removed && !self ? (
                      <select
                        className="input w-36 py-1.5"
                        value={m.organizationRole}
                        disabled={changeRole.isPending}
                        aria-label={t('team.colRole')}
                        onChange={(e) => changeRole.mutate({ member: m, role: e.target.value })}
                      >
                        {['OWNER', 'MEMBER'].map((r) => <option key={r} value={r}>{t(`status.orgRole.${r}`)}</option>)}
                      </select>
                    ) : (
                      <span className="font-medium">{t(`status.orgRole.${m.organizationRole}`)}</span>
                    )}
                  </td>
                  <td>
                    <StatusBadge domain="orgMembership" value={removed ? 'REMOVED' : m.accountStatus === 'INVITED' ? 'INVITED' : 'ACTIVE'} />
                    {removed && m.removedAt && <p className="mt-1 text-xs text-slate-500">{formatDate(m.removedAt)}</p>}
                  </td>
                  {owner && (
                    <td className="text-end">
                      {!removed && !self && <Button size="sm" variant="ghost" onClick={() => setRemoving(m)}>{t('pro.team.remove')}</Button>}
                    </td>
                  )}
                </tr>
              )
            })}
          </Table>
        )}
      </Card>
      {owner && <InviteMemberModal open={inviting} onClose={() => setInviting(false)} />}
      <ConfirmModal
        open={!!removing}
        title={t('pro.team.removeTitle', { email: removing?.email ?? '' })}
        message={t('pro.team.removeMessage')}
        loading={remove.isPending}
        error={remove.error}
        onClose={() => { setRemoving(null); remove.reset() }}
        onConfirm={() => remove.mutate(removing, { onSuccess: () => setRemoving(null) })}
      />
    </>
  )
}

function InviteMemberModal({ open, onClose }) {
  const { t, i18n } = useTranslation()
  const { register, handleSubmit, reset, setError, formState } = useForm({ resolver: zodResolver(inviteSchema) })
  const err = useFieldError(formState)
  const invite = useInviteMember(onClose)
  useEffect(() => {
    if (open) { reset({ email: '', locale: i18n.language }); invite.reset() }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open])
  return (
    <Modal
      open={open}
      onClose={onClose}
      title={t('pro.team.invite')}
      footer={<><Button variant="outline" onClick={onClose}>{t('common.cancel')}</Button><Button type="submit" form="pro-invite" loading={invite.isPending}>{t('team.sendInvite')}</Button></>}
    >
      <form id="pro-invite" noValidate className="grid gap-4" onSubmit={handleSubmit((v) => invite.mutate(v, { onError: (e) => applyServerErrors(e, setError) }))}>
        <Field label={t('auth.email')} error={err('email')}><input type="email" className="input" dir="ltr" autoComplete="off" {...register('email')} /></Field>
        <Field label={t('team.locale')} error={err('locale')}>
          <select className="input" {...register('locale')}>
            <option value="fr">Français</option><option value="ar">العربية</option><option value="en">English</option>
          </select>
        </Field>
        <p className="text-xs text-slate-500">{t('pro.team.inviteHint')}</p>
        <FormError error={invite.error} />
      </form>
    </Modal>
  )
}
