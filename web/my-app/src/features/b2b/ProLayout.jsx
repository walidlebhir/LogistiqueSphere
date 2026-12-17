import { Link, Navigate, NavLink, Outlet, useLocation } from 'react-router'
import { useTranslation } from 'react-i18next'
import { ArrowLeftRight, BookUser, Building2, Code, House, LogOut, Package, ShieldCheck, ShieldX, Truck, Wallet, X } from 'lucide-react'
import { Logo } from '@/components/ui/Logo'
import { Breadcrumb, Divider, MenuButton, UserChip } from '@/components/layout/TopbarParts'
import { LanguageSwitcher } from '@/components/ui/LanguageSwitcher'
import { cn } from '@/lib/cn'
import { initials } from '@/lib/format'
import { env } from '@/config/env'
import { isActiveBusinessCustomer, useAuthStore } from '@/stores/authStore'
import { useUiStore } from '@/stores/uiStore'
import { useSession } from '@/features/auth/useSession'

/**
 * Menu de l'espace client professionnel. `owner` : écran réservé au propriétaire du compte
 * (gestion de l'équipe, des clés d'API et de l'organisation, spec 03 §1 rôles OWNER / MEMBER).
 */
export const PRO_NAVIGATION = [
  { path: 'dashboard', label: 'pro.nav.dashboard', icon: House },
  { path: 'shipments', label: 'pro.nav.shipments', icon: Package },
  // Marketplace : comparer et choisir une entreprise de livraison (spec 03, même catalogue que le visiteur).
  { path: 'carriers', label: 'pro.nav.carriers', icon: Truck },
  { path: 'recipients', label: 'pro.nav.recipients', icon: BookUser },
  { path: 'cod', label: 'pro.nav.cod', icon: Wallet },
  { path: 'team', label: 'pro.nav.team', icon: ShieldCheck },
  { path: 'api-keys', label: 'pro.nav.apiKeys', icon: Code, owner: true },
  { path: 'organization', label: 'pro.nav.organization', icon: Building2 },
]

/** Vrai si le compte connecté est propriétaire (OWNER) de l'organisation cliente. */
export const useIsOwner = () => useAuthStore((s) => s.customer?.organizationRole === 'OWNER')

/**
 * Garde de l'espace pro : seul un client professionnel membre actif de son organisation y entre.
 * Un membre retiré (MEMBERSHIP_REVOKED) voit un message explicite. Confort d'interface :
 * le serveur refuse de toute façon (403 BUSINESS_ACCOUNT_REQUIRED / MEMBERSHIP_REVOKED, RG-TR-13).
 */
export function RequireBusinessCustomer() {
  const { t } = useTranslation()
  const customer = useAuthStore((s) => s.customer)
  const memberships = useAuthStore((s) => s.memberships)
  const { logout } = useSession()
  if (isActiveBusinessCustomer(customer)) return <Outlet />
  if (!customer && memberships.length > 0) return <Navigate to="/espaces" replace />
  const code = customer?.type === 'BUSINESS' ? 'MEMBERSHIP_REVOKED' : 'BUSINESS_ACCOUNT_REQUIRED'
  return (
    <div className="grid min-h-screen place-items-center bg-canvas p-6">
      <div className="card flex max-w-lg animate-pop flex-col items-center gap-3 px-8 py-12 text-center shadow-lift">
        <span className="grid size-14 place-items-center rounded-2xl bg-red-50 text-red-600 ring-8 ring-red-50/50"><ShieldX className="size-6" aria-hidden /></span>
        <p className="font-bold">{t(`errors.${code}`)}</p>
        <p className="text-sm text-slate-500">{t('pro.guard.hint')}</p>
        <div className="mt-2 flex gap-3">
          {code === 'BUSINESS_ACCOUNT_REQUIRED' && <Link to="/pro/inscription" className="text-sm font-semibold text-brand">{t('pro.guard.register')}</Link>}
          <button type="button" onClick={logout} className="text-sm font-semibold text-slate-500 hover:text-ink">{t('nav.logout')}</button>
        </div>
      </div>
    </div>
  )
}

/** Gabarit de l'espace client professionnel : barre latérale (organisation, menu) + barre supérieure. */
export function ProLayout() {
  const { t } = useTranslation()
  const customer = useAuthStore((s) => s.customer)
  const user = useAuthStore((s) => s.user)
  const hasCarrierSpace = useAuthStore((s) => s.memberships.length > 0)
  const owner = customer?.organizationRole === 'OWNER'
  const { sidebarOpen, closeSidebar, toggleSidebar } = useUiStore()
  const { logout } = useSession()
  const orgName = customer?.organization?.legalName ?? ''
  const { pathname } = useLocation()
  const current = PRO_NAVIGATION.find((i) => i.path === pathname.split('/')[2])
  const page = current ? { label: t(current.label), icon: current.icon } : null

  return (
    <div className="flex min-h-screen">
      <div className={cn('fixed inset-0 z-30 animate-fade-in bg-navy/60 backdrop-blur-[2px] lg:hidden', sidebarOpen ? 'block' : 'hidden')} onClick={closeSidebar} aria-hidden />
      <aside
        className={cn(
          'bg-navy-glow fixed inset-y-0 start-0 z-40 flex w-[260px] flex-col border-e border-white/5 px-4 py-6 text-slate-300 transition-transform duration-300 ease-out lg:sticky lg:top-0 lg:h-screen',
          !sidebarOpen && 'max-lg:ltr:-translate-x-full max-lg:rtl:translate-x-full',
        )}
      >
        <div className="flex items-center justify-between px-2 pb-5">
          <Logo />
          <button type="button" className="text-slate-400 lg:hidden" onClick={closeSidebar} aria-label={t('common.close')}>
            <X className="size-5" />
          </button>
        </div>
        <div className="mb-2 flex items-center gap-3 rounded-xl border border-white/10 bg-white/[.06] p-3 shadow-[inset_0_1px_0_rgba(255,255,255,.06)]">
          <span className="grid size-8 shrink-0 place-items-center rounded-lg bg-gradient-to-br from-brand-light to-brand-dark text-[13px] font-extrabold text-white shadow-brand">{initials(orgName)}</span>
          <div className="min-w-0 flex-1">
            <b className="block truncate text-[13px] text-white">{orgName}</b>
            <small className="block truncate text-[11px] text-slate-400">{t(`status.orgRole.${customer?.organizationRole ?? 'MEMBER'}`)}</small>
          </div>
          {hasCarrierSpace && (
            <Link to="/espaces" className="text-slate-400 hover:text-white" title={t('nav.switchTenant')} aria-label={t('nav.switchTenant')}>
              <ArrowLeftRight className="size-4" />
            </Link>
          )}
        </div>
        <p className="px-3 pb-2 pt-4 text-[10.5px] font-semibold uppercase tracking-[.1em] text-slate-500">{t('pro.nav.section')}</p>
        <nav className="min-h-0 flex-1 overflow-y-auto" aria-label={t('pro.nav.section')}>
          <ul>
            {PRO_NAVIGATION.filter((i) => !i.owner || owner).map((item) => (
              <li key={item.path}>
                <NavLink
                  to={`/pro/${item.path}`}
                  onClick={closeSidebar}
                  className={({ isActive }) =>
                    cn(
                      'group relative mb-0.5 flex items-center gap-3 rounded-[10px] px-3 py-2.5 text-[13.5px] font-medium transition-all duration-150',
                      isActive
                                ? 'bg-gradient-to-r from-brand to-brand-light text-white shadow-[0_8px_20px_-8px_rgba(242,107,29,.9)]'
                                : 'hover:bg-white/[.07] hover:text-white',
                    )
                  }
                >
                  <item.icon className="size-[18px] shrink-0 transition-transform group-hover:scale-110" aria-hidden />
                  <span className="flex-1">{t(item.label)}</span>
                </NavLink>
              </li>
            ))}
          </ul>
        </nav>
        <button type="button" onClick={logout} className="mt-3 flex items-center gap-3 rounded-[10px] border-t border-white/10 px-3 pt-4 pb-2.5 text-[13.5px] font-medium text-slate-400 transition-colors hover:text-red-300">
          <LogOut className="size-[18px] rtl:rotate-180" aria-hidden /> {t('nav.logout')}
        </button>
      </aside>

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-20 flex h-[72px] items-center gap-3 border-b border-line bg-white/85 px-4 backdrop-blur-xl backdrop-saturate-150 sm:gap-4 sm:px-8">
          <MenuButton onClick={toggleSidebar} />
          <Breadcrumb root={orgName || t('pro.topbar')} page={page} />
          <div className="ms-auto flex items-center gap-2 sm:gap-3">
            <LanguageSwitcher />
            {user && (
              <>
                <Divider />
                <UserChip user={user} role={t(`status.orgRole.${customer?.organizationRole ?? 'MEMBER'}`)} />
              </>
            )}
          </div>
        </header>
        {env.useMock && <p className="border-b border-orange-200/60 bg-gradient-to-r from-orange-50 via-brand-soft to-orange-50 px-7 py-1.5 text-center text-xs font-medium text-orange-800">{t('common.mockBanner')}</p>}
        <main className="mx-auto w-full max-w-[1400px] flex-1 animate-fade-up px-4 py-7 sm:px-8 sm:py-8">
          <Outlet />
        </main>
      </div>
    </div>
  )
}

/** Écran réservé au propriétaire : les membres voient un refus explicite (403 OWNER_REQUIRED côté serveur). */
export function RequireOwner({ children }) {
  const { t } = useTranslation()
  const owner = useIsOwner()
  if (owner) return children
  return (
    <div className="card mx-auto mt-10 flex max-w-lg flex-col items-center gap-3 py-12 text-center">
      <span className="grid size-14 place-items-center rounded-2xl bg-red-50 text-red-600 ring-8 ring-red-50/50"><ShieldX className="size-6" aria-hidden /></span>
      <p className="font-bold">{t('errors.OWNER_REQUIRED')}</p>
      <p className="text-sm text-slate-500">{t('pro.guard.ownerHint')}</p>
    </div>
  )
}
