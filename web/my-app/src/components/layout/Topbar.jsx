import { Link, useLocation } from 'react-router'
import { useTranslation } from 'react-i18next'
import { useQuery } from '@tanstack/react-query'
import { Bell, Search } from 'lucide-react'
import { LanguageSwitcher } from '@/components/ui/LanguageSwitcher'
import { useUiStore } from '@/stores/uiStore'
import { useAuthStore } from '@/stores/authStore'
import { useTenant } from '@/lib/useTenant'
import { can } from '@/lib/permissions'
import { incidentsApi } from '@/api/endpoints'
import { keys } from '@/api/queryClient'
import { NAVIGATION } from './navigation'
import { Breadcrumb, Divider, MenuButton, UserChip } from './TopbarParts'

const ITEMS = NAVIGATION.flatMap((g) => g.items)

/** Barre supérieure : fil d'Ariane, recherche, alertes (incidents ouverts), langue, « Mon compte ». */
export function Topbar() {
  const { t } = useTranslation()
  const { pathname } = useLocation()
  const toggleSidebar = useUiStore((s) => s.toggleSidebar)
  const user = useAuthStore((s) => s.user)
  const { tenantId, membership, role } = useTenant()

  const segment = pathname.split('/')[3]
  const item = ITEMS.find((i) => i.path === segment)
  const page = item ? { label: t(item.label), icon: item.icon } : segment === 'account' ? { label: t('nav.account') } : null

  // Même requête que la barre latérale (mise en cache, aucun appel supplémentaire).
  const canIncidents = role !== 'DRIVER' && can(role, 'incidents.read')
  const { data: openIncidents } = useQuery({
    queryKey: keys.incidents(tenantId, { status: 'OPEN', size: 1 }),
    queryFn: () => incidentsApi.list(tenantId, { status: 'OPEN', size: 1 }),
    enabled: canIncidents,
  })
  const alerts = openIncidents?.totalElements ?? 0

  return (
    <header className="sticky top-0 z-20 flex h-[72px] items-center gap-3 border-b border-line bg-white/85 px-4 backdrop-blur-xl backdrop-saturate-150 sm:gap-4 sm:px-8">
      <MenuButton onClick={toggleSidebar} />
      <Breadcrumb root={membership?.name} page={page} />

      <label className="ms-auto hidden w-full max-w-[340px] items-center gap-2.5 rounded-xl border border-line bg-slate-50 px-3.5 py-2.5 text-slate-400 transition-[border-color,box-shadow,background-color] hover:border-slate-300 focus-within:border-brand focus-within:bg-white focus-within:ring-4 focus-within:ring-brand/15 lg:flex">
        <Search className="size-4 shrink-0" aria-hidden />
        <span className="sr-only">{t('common.search')}</span>
        <input type="search" placeholder={t('nav.searchPlaceholder')} className="w-full bg-transparent text-[13px] text-ink outline-none placeholder:text-slate-400" />
      </label>

      <div className="ms-auto flex items-center gap-2 sm:gap-3 lg:ms-0">
        {canIncidents && (
          <Link
            to={`/t/${tenantId}/incidents`}
            className="relative grid size-10 place-items-center rounded-xl border border-line bg-white text-slate-500 shadow-[0_1px_2px_rgba(11,31,58,.05)] transition-colors hover:bg-slate-50 hover:text-ink"
            title={t('nav.incidents')}
            aria-label={`${t('nav.incidents')}${alerts ? ` (${alerts})` : ''}`}
          >
            <Bell className="size-[18px]" aria-hidden />
            {alerts > 0 && (
              <span className="absolute -end-1 -top-1 grid h-5 min-w-5 place-items-center rounded-full bg-brand px-1 text-[10.5px] font-bold text-white ring-2 ring-white">
                {alerts > 9 ? '9+' : alerts}
              </span>
            )}
          </Link>
        )}
        <LanguageSwitcher />
        {user && (
          <>
            <Divider />
            <UserChip user={user} role={role && t(`status.role.${role}`)} to={`/t/${tenantId}/account`} title={t('nav.account')} />
          </>
        )}
      </div>
    </header>
  )
}
