import { Link, NavLink } from 'react-router'
import { useTranslation } from 'react-i18next'
import { useQuery } from '@tanstack/react-query'
import { ArrowLeftRight, LogOut, X } from 'lucide-react'
import { Logo } from '@/components/ui/Logo'
import { cn } from '@/lib/cn'
import { initials } from '@/lib/format'
import { can } from '@/lib/permissions'
import { useTenant } from '@/lib/useTenant'
import { useAuthStore } from '@/stores/authStore'
import { useUiStore } from '@/stores/uiStore'
import { incidentsApi } from '@/api/endpoints'
import { keys } from '@/api/queryClient'
import { useSession } from '@/features/auth/useSession'
import { NAVIGATION } from './navigation'

/** Une entrée est visible si le rôle a la permission (ou figure dans `roles` pour un écran à venir). */
const isVisible = (item, role) =>
  !item.hideFor?.includes(role) &&
  (item.permission ? can(role, item.permission) : item.roles ? item.roles.includes(role) : true)

/** Barre latérale bleu nuit : tenant courant, menu filtré par rôle, compteurs, déconnexion. */
export function Sidebar() {
  const { t } = useTranslation()
  const { tenantId, membership, role } = useTenant()
  const membershipsCount = useAuthStore((s) => s.memberships.length)
  const { sidebarOpen, closeSidebar } = useUiStore()
  const { logout } = useSession()

  // Compteur d'incidents ouverts (tous les membres peuvent lire les incidents).
  const { data: openIncidents } = useQuery({
    queryKey: keys.incidents(tenantId, { status: 'OPEN', size: 1 }),
    queryFn: () => incidentsApi.list(tenantId, { status: 'OPEN', size: 1 }),
    enabled: role !== 'DRIVER',
  })
  const counters = { openIncidents: openIncidents?.totalElements }

  return (
    <>
      <div className={cn('fixed inset-0 z-30 animate-fade-in bg-navy/60 backdrop-blur-[2px] lg:hidden', sidebarOpen ? 'block' : 'hidden')} onClick={closeSidebar} aria-hidden />
      <aside
        className={cn(
          'bg-navy-glow fixed inset-y-0 start-0 z-40 flex w-[260px] flex-col border-e border-white/5 px-4 py-6 text-slate-300 transition-transform duration-300 ease-out lg:sticky lg:top-0 lg:h-screen',
          // Tiroir fermé sur mobile uniquement : hors de l'écran côté « début » (gauche en LTR, droite en RTL).
          !sidebarOpen && 'max-lg:ltr:-translate-x-full max-lg:rtl:translate-x-full',
        )}
      >
        <div className="flex items-center justify-between px-2 pb-5">
          <Logo />
          <button type="button" className="text-slate-400 lg:hidden" onClick={closeSidebar} aria-label={t('common.close')}>
            <X className="size-5" />
          </button>
        </div>

        {membership && (
          <div className="mb-2 flex items-center gap-3 rounded-xl border border-white/10 bg-white/[.06] p-3 shadow-[inset_0_1px_0_rgba(255,255,255,.06)]">
            <span className="grid size-8 shrink-0 place-items-center rounded-lg bg-gradient-to-br from-brand-light to-brand-dark text-[13px] font-extrabold text-white shadow-brand">{initials(membership.name)}</span>
            <div className="min-w-0 flex-1">
              <b className="block truncate text-[13px] text-white">{membership.name}</b>
              <small className="block truncate text-[11px] text-slate-400">{t(`status.role.${membership.role}`)}</small>
            </div>
            {membershipsCount > 1 && (
              <Link to="/espaces" className="text-slate-400 hover:text-white" title={t('nav.switchTenant')} aria-label={t('nav.switchTenant')}>
                <ArrowLeftRight className="size-4" />
              </Link>
            )}
          </div>
        )}

        <nav className="min-h-0 flex-1 overflow-y-auto" aria-label="Business">
          {NAVIGATION.map((group) => {
            const items = group.items.filter((i) => isVisible(i, role))
            if (!items.length) return null
            return (
              <div key={group.section}>
                <p className="px-3 pb-2 pt-4 text-[10.5px] font-semibold uppercase tracking-[.1em] text-slate-500">{t(group.section)}</p>
                <ul>
                  {items.map((item) => {
                    const count = item.badge ? counters[item.badge] : null
                    return (
                      <li key={item.path}>
                        <NavLink
                          to={`/t/${tenantId}/${item.path}`}
                          onClick={closeSidebar}
                          className={({ isActive }) =>
                            cn(
                              'group relative mb-0.5 flex items-center gap-3 rounded-[10px] px-3 py-2.5 text-[13.5px] font-medium transition-all duration-150',
                              isActive
                                ? 'bg-gradient-to-r from-brand to-brand-light text-white shadow-[0_8px_20px_-8px_rgba(242,107,29,.9)]'
                                : 'hover:bg-white/[.07] hover:text-white',
                              item.soon && 'opacity-60',
                            )
                          }
                        >
                          <item.icon className="size-[18px] shrink-0 transition-transform group-hover:scale-110" aria-hidden />
                          <span className="flex-1">{t(item.label)}</span>
                          {count > 0 && <span className={cn('rounded-full px-2 py-0.5 text-[11px] font-semibold', 'bg-white/15 text-white')}>{count}</span>}
                        </NavLink>
                      </li>
                    )
                  })}
                </ul>
              </div>
            )
          })}
        </nav>

        <button type="button" onClick={logout} className="mt-3 flex items-center gap-3 rounded-[10px] border-t border-white/10 px-3 pt-4 pb-2.5 text-[13.5px] font-medium text-slate-400 transition-colors hover:text-red-300">
          <LogOut className="size-[18px] rtl:rotate-180" aria-hidden /> {t('nav.logout')}
        </button>
      </aside>
    </>
  )
}
