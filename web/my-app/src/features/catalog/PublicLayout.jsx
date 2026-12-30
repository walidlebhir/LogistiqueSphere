import { Link, NavLink, Outlet } from 'react-router'
import { useTranslation } from 'react-i18next'
import { LogIn } from 'lucide-react'
import { Logo } from '@/components/ui/Logo'
import { Button } from '@/components/ui/Button'
import { LanguageSwitcher } from '@/components/ui/LanguageSwitcher'
import { env } from '@/config/env'
import { useAuthStore } from '@/stores/authStore'
import { cn } from '@/lib/cn'

/**
 * Gabarit des pages publiques de la marketplace (visiteur ou client connecté) : barre de navigation
 * simple, contenu, pied de page. Aucune garde : la consultation ne demande pas de compte (spec 01).
 */
export function PublicLayout() {
  const { t } = useTranslation()
  const signedIn = useAuthStore((s) => !!(s.accessToken || s.refreshToken))
  const customer = useAuthStore(s => s.customer)
  return (
    <div className="flex min-h-screen flex-col">
      <header className="bg-navy-glow sticky top-0 z-30 border-b border-white/5 text-slate-300 shadow-[0_8px_24px_-16px_rgba(11,31,58,.8)]">
        <nav className="mx-auto flex max-w-7xl items-center flex-wrap gap-3 px-4 py-4 sm:gap-5 sm:px-5" aria-label="Site">
          <Link to="/" aria-label="LogiSphere"><Logo /></Link>
          <NavLink to="/marketplace" end={false}
            className={({ isActive }) => cn('hidden rounded-lg px-3 py-1.5 text-[13.5px] font-semibold transition-colors sm:block', isActive ? 'bg-white/10 text-white' : 'hover:bg-white/5 hover:text-white')}>
            {t('catalog.nav')}
          </NavLink>
          <NavLink to="/marketplace/tracking" className={({ isActive }) => cn('rounded-lg px-2 py-1.5 text-sm font-semibold transition-colors', isActive ? 'bg-white/10 text-white' : 'hover:bg-white/5 hover:text-white')}>{t('customerTracking.publicNav')}</NavLink>
          {signedIn && customer && <Link to="/marketplace/my-shipments" className="rounded-lg px-2 py-1.5 text-sm font-semibold hover:bg-white/5 hover:text-white">{t('customerTracking.myShipments')}</Link>}
          <div className="ms-auto flex items-center gap-2 sm:gap-4">
            <LanguageSwitcher dark />
            <Link to={signedIn ? '/espaces' : '/login'}>
              <Button size="sm"><LogIn className="size-4 rtl:rotate-180" aria-hidden />{t(signedIn ? 'catalog.mySpace' : 'landing.menu.login')}</Button>
            </Link>
          </div>
        </nav>
      </header>
      {env.useMock && <p className="border-b border-orange-200/60 bg-gradient-to-r from-orange-50 via-brand-soft to-orange-50 px-7 py-1.5 text-center text-xs font-medium text-orange-800">{t('common.mockBanner')}</p>}
      <main className="flex-1 animate-fade-in">
        <Outlet />
      </main>
      <footer className="border-t border-line bg-white">
        <div className="mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-3 px-5 py-6 text-xs text-slate-500">
          <Link to="/" aria-label="LogiSphere"><Logo light={false} /></Link>
          <p>© LogiSphere</p>
        </div>
      </footer>
    </div>
  )
}
