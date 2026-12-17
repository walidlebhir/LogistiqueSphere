import { useEffect, useMemo, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Copy, Plus, UserCog } from 'lucide-react'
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
import { ROLES } from '@/lib/permissions'
import { useTenant } from '@/lib/useTenant'
import { env } from '@/config/env'
import { toast } from '@/stores/toastStore'
import { useAuthStore } from '@/stores/authStore'
import { useSites } from '@/features/sites/api'
import { useChangeRole, useEmployees, useInviteEmployee, useToggleEmployee } from './api'

const inviteSchema = z.object({
  email: z.email('validation.email'),
  role: z.enum(ROLES),
  agencyId: z.string().optional(),
  locale: z.enum(['fr', 'ar', 'en']),
})

/**
 * Équipe et rôles (spec 02 admin, TenantService) — réservé à l'ADMIN :
 * invitation (e-mail d'activation), changement de rôle / agence, désactivation et réactivation.
 * Règles serveur gérées : quota d'utilisateurs (QUOTA_EXCEEDED), dernier administrateur (LAST_ADMIN), doublon (CONFLICT).
 */
export default function TeamPage() {
  const { t } = useTranslation()
  const { tenantId } = useTenant()
  const me = useAuthStore((s) => s.user)
  const employees = useEmployees(tenantId)
  const sites = useSites(tenantId)
  const agencies = useMemo(() => (sites.data ?? []).filter((s) => s.kind === 'AGENCY' && s.status === 'ACTIVE'), [sites.data])
  const agencyName = useMemo(() => Object.fromEntries((sites.data ?? []).map((a) => [a.id, a.name])), [sites.data])
  const [inviting, setInviting] = useState(false)
  const [changing, setChanging] = useState(null)
  const [toggling, setToggling] = useState(null)
  const toggle = useToggleEmployee(tenantId)

  return (
    <>
      <PageHeader
        title={t('team.title')}
        subtitle={t('team.subtitle')}
        actions={<Button onClick={() => setInviting(true)}><Plus className="size-4" aria-hidden />{t('team.invite')}</Button>}
      />
      <Card>
        {employees.isPending ? (
          <TableSkeleton />
        ) : employees.isError ? (
          <ErrorState error={employees.error} onRetry={employees.refetch} />
        ) : employees.data.length === 0 ? (
          <EmptyState message={t('team.empty')} />
        ) : (
          <Table
            minWidth={860}
            columns={[
              { label: t('team.colMember') },
              { label: t('team.colRole') },
              { label: t('team.colAgency') },
              { label: t('common.status') },
              { label: t('common.actions'), end: true },
            ]}
          >
            {employees.data.map((e) => {
              const self = e.userId && e.userId === me?.id
              return (
                <tr key={e.id}>
                  <td>
                    <div className="flex items-center gap-3">
                      <Avatar name={e.fullName} />
                      <div>
                        <p className="font-semibold">{e.firstName ? e.fullName : t('team.pendingName')}{self && <span className="ms-1 text-xs text-slate-400">({t('team.you')})</span>}</p>
                        <p className="text-xs text-slate-500" dir="ltr">{e.email}</p>
                      </div>
                    </div>
                  </td>
                  <td className="font-medium">{t(`status.role.${e.role}`)}</td>
                  <td className="text-slate-600">{agencyName[e.agencyId] ?? t('team.allAgencies')}</td>
                  <td>
                    <StatusBadge domain="employee" value={e.status} />
                    {e.status === 'INVITED' && <p className="mt-1 text-xs text-slate-500">{t('team.invitedOn', { date: formatDate(e.invitedAt) })}</p>}
                  </td>
                  <td className="text-end">
                    <div className="inline-flex gap-1">
                      {e.status === 'INVITED' && env.useMock && <CopyActivationLink employee={e} />}
                      {e.status !== 'DISABLED' && (
                        <Button size="sm" variant="outline" onClick={() => setChanging(e)}><UserCog className="size-3.5" aria-hidden />{t('team.changeRole')}</Button>
                      )}
                      {!self && (
                        <Button size="sm" variant={e.status === 'DISABLED' ? 'dark' : 'ghost'} onClick={() => setToggling(e)}>
                          {e.status === 'DISABLED' ? t('team.reactivate') : t('team.disable')}
                        </Button>
                      )}
                    </div>
                  </td>
                </tr>
              )
            })}
          </Table>
        )}
      </Card>

      <InviteModal open={inviting} agencies={agencies} tenantId={tenantId} onClose={() => setInviting(false)} />
      <RoleModal employee={changing} agencies={agencies} tenantId={tenantId} onClose={() => setChanging(null)} />
      <ConfirmModal
        open={!!toggling}
        title={toggling ? t(toggling.status === 'DISABLED' ? 'team.reactivateTitle' : 'team.disableTitle', { email: toggling.email }) : ''}
        message={toggling?.status === 'DISABLED' ? t('team.reactivateMessage') : t('team.disableMessage')}
        tone={toggling?.status === 'DISABLED' ? 'primary' : 'danger'}
        loading={toggle.isPending}
        error={toggle.error}
        onClose={() => { setToggling(null); toggle.reset() }}
        onConfirm={() => toggle.mutate(toggling, { onSuccess: () => setToggling(null) })}
      />
    </>
  )
}

/** Mode simulé uniquement : le lien d'activation que le backend enverrait par e-mail. */
function CopyActivationLink({ employee }) {
  const { t } = useTranslation()
  const link = `${window.location.origin}/activation?token=invite-${employee.id}`
  return (
    <Button size="sm" variant="ghost" title={link} onClick={() => navigator.clipboard?.writeText(link).then(() => toast.success(t('team.linkCopied')))}>
      <Copy className="size-3.5" aria-hidden />{t('team.activationLink')}
    </Button>
  )
}

function InviteModal({ open, agencies, tenantId, onClose }) {
  const { t, i18n } = useTranslation()
  const { register, handleSubmit, reset, setError, formState } = useForm({ resolver: zodResolver(inviteSchema) })
  const err = useFieldError(formState)
  const invite = useInviteEmployee(tenantId, onClose)

  useEffect(() => {
    if (open) {
      reset({ email: '', role: 'DISPATCHER', agencyId: '', locale: i18n.language })
      invite.reset()
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open])

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={t('team.inviteTitle')}
      footer={
        <>
          <Button variant="outline" onClick={onClose}>{t('common.cancel')}</Button>
          <Button type="submit" form="invite-form" loading={invite.isPending}>{t('team.sendInvite')}</Button>
        </>
      }
    >
      <form
        id="invite-form"
        noValidate
        className="grid gap-4 sm:grid-cols-2"
        onSubmit={handleSubmit((v) => invite.mutate({ ...v, agencyId: v.agencyId || null }, { onError: (e) => applyServerErrors(e, setError) }))}
      >
        <Field label={t('auth.email')} error={err('email')} className="sm:col-span-2">
          <input type="email" className="input" dir="ltr" autoComplete="off" {...register('email')} />
        </Field>
        <Field label={t('team.colRole')} error={err('role')}>
          <select className="input" {...register('role')}>
            {ROLES.map((r) => <option key={r} value={r}>{t(`status.role.${r}`)}</option>)}
          </select>
        </Field>
        <Field label={t('team.colAgency')} error={err('agencyId')}>
          <select className="input" {...register('agencyId')}>
            <option value="">{t('team.allAgencies')}</option>
            {agencies.map((a) => <option key={a.id} value={a.id}>{a.name}</option>)}
          </select>
        </Field>
        <Field label={t('team.locale')} error={err('locale')}>
          <select className="input" {...register('locale')}>
            <option value="fr">Français</option>
            <option value="ar">العربية</option>
            <option value="en">English</option>
          </select>
        </Field>
        <p className="self-end pb-2 text-xs text-slate-500 sm:col-span-1">{t('team.inviteHint')}</p>
        <FormError error={invite.error} className="sm:col-span-2" />
      </form>
    </Modal>
  )
}

function RoleModal({ employee, agencies, tenantId, onClose }) {
  const { t } = useTranslation()
  return (
    <Modal open={!!employee} onClose={onClose} title={employee ? t('team.changeRoleTitle', { email: employee.email }) : ''}>
      {employee && <RoleForm key={employee.id} employee={employee} agencies={agencies} tenantId={tenantId} onClose={onClose} />}
    </Modal>
  )
}

function RoleForm({ employee, agencies, tenantId, onClose }) {
  const { t } = useTranslation()
  const [role, setRole] = useState(employee.role)
  const [agencyId, setAgencyId] = useState(employee.agencyId ?? '')
  const change = useChangeRole(tenantId, onClose)
  return (
    <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); change.mutate({ employee, role, agencyId }) }}>
      <Field label={t('team.colRole')}>
        <select className="input" value={role} onChange={(e) => setRole(e.target.value)}>
          {ROLES.map((r) => <option key={r} value={r}>{t(`status.role.${r}`)}</option>)}
        </select>
      </Field>
      <Field label={t('team.colAgency')}>
        <select className="input" value={agencyId} onChange={(e) => setAgencyId(e.target.value)}>
          <option value="">{t('team.allAgencies')}</option>
          {agencies.map((a) => <option key={a.id} value={a.id}>{a.name}</option>)}
        </select>
      </Field>
      <FormError error={change.error} />
      <div className="-mx-6 -mb-5 flex justify-end gap-2 border-t border-line px-6 py-4">
        <Button variant="outline" onClick={onClose}>{t('common.cancel')}</Button>
        <Button type="submit" loading={change.isPending}>{t('common.save')}</Button>
      </div>
    </form>
  )
}
