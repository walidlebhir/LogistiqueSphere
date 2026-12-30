import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { useTranslation } from 'react-i18next'
import { Briefcase, Building2, ChevronRight, LogOut } from 'lucide-react'
import { Button } from '@/components/ui/Button'
import { Badge } from '@/components/ui/Badge'
import { FormError } from '@/components/ui/FormError'
import { tenantApi } from '@/api/endpoints'
import { isActiveBusinessCustomer, useAuthStore } from '@/stores/authStore'
import { AuthShell } from './AuthShell'
import { homePathOf, PRO_HOME, useSession } from './useSession'

/**
 * Choix de l'espace de travail : un utilisateur peut appartenir à plusieurs transporteurs
 * (comptes globaux, US-ADM-04 CA5) et doit accepter une invitation avant d'y accéder.
 */
export default function TenantsPage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const memberships = useAuthStore((s) => s.memberships)
  const user = useAuthStore((s) => s.user)
  const customer = useAuthStore((s) => s.customer)
  const pro = isActiveBusinessCustomer(customer)
  const { loadProfile, logout } = useSession()
  const [pending, setPending] = useState(null)
  const [error, setError] = useState(null)

  const accept = async (m) => {
    setPending(m.tenantId)
    setError(null)
    try {
      await tenantApi.acceptInvitation(m.tenantId)
      const updated = await loadProfile()
      navigate(homePathOf(updated.find((x) => x.tenantId === m.tenantId)))
    } catch (e) {
      setError(e)
    } finally {
      setPending(null)
    }
  }

  return (
    <AuthShell icon={Building2} title={t('tenants.title', { name: user?.firstName ?? '' })} subtitle={t('tenants.subtitle')}>
      {/* Un même compte peut être client professionnel ET membre d'un transporteur : accès aux deux espaces. */}
      {pro && (
        <Link to={PRO_HOME} className="mb-3 flex items-center gap-3 rounded-xl border border-brand/40 bg-brand-soft/40 p-4">
          <Briefcase className="size-5 text-brand" aria-hidden />
          <div className="min-w-0 flex-1">
            <p className="truncate font-bold">{customer.organization?.legalName}</p>
            <p className="text-xs text-slate-500">{t('tenants.proSpace')}</p>
          </div>
          <ChevronRight className="size-4 text-brand rtl:rotate-180" aria-hidden />
        </Link>
      )}
      {customer?.type === 'INDIVIDUAL' && <Link to="/marketplace/my-shipments" className="mb-3 flex items-center gap-3 rounded-xl border border-brand/40 bg-brand-soft/40 p-4"><Briefcase className="size-5 text-brand" aria-hidden /><span className="flex-1 font-bold">{t('customerTracking.myShipments')}</span><ChevronRight className="size-4 text-brand rtl:rotate-180" aria-hidden /></Link>}
      {memberships.length === 0 && (pro || customer?.type === 'INDIVIDUAL') ? null : memberships.length === 0 ? (
        <p className="rounded-lg bg-canvas p-4 text-sm text-slate-600">{t('tenants.none')}</p>
      ) : (
        <ul className="space-y-3">
          {memberships.map((m) => (
            <li key={m.tenantId} className="flex items-center gap-3 rounded-xl border border-line p-4">
              <div className="min-w-0 flex-1">
                <p className="truncate font-bold">{m.name}</p>
                <p className="text-xs text-slate-500">{t(`status.role.${m.role}`)}</p>
                {m.tenantStatus !== 'ACTIVE' && <Badge tone="amber" className="mt-1">{t(`status.tenant.${m.tenantStatus}`, { defaultValue: m.tenantStatus })}</Badge>}
              </div>
              {m.membershipStatus === 'INVITED' ? (
                <Button size="sm" loading={pending === m.tenantId} onClick={() => accept(m)}>{t('tenants.accept')}</Button>
              ) : (
                <Link to={homePathOf(m)} className="inline-flex items-center gap-1 text-sm font-semibold text-brand">
                  {t('tenants.open')} <ChevronRight className="size-4 rtl:rotate-180" aria-hidden />
                </Link>
              )}
            </li>
          ))}
        </ul>
      )}
      <FormError error={error} className="mt-4" />
      <button type="button" onClick={logout} className="mt-6 inline-flex items-center gap-2 text-sm font-semibold text-slate-500 hover:text-ink">
        <LogOut className="size-4 rtl:rotate-180" aria-hidden /> {t('nav.logout')}
      </button>
    </AuthShell>
  )
}
