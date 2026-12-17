import { Link } from 'react-router'
import { useTranslation } from 'react-i18next'
import { ArrowLeft } from 'lucide-react'
import { Logo } from '@/components/ui/Logo'
import { LanguageSwitcher } from '@/components/ui/LanguageSwitcher'
// Illustration SVG originale du projet (aucune licence tierce).
import authWarehouse from '@/assets/illustrations/auth-warehouse.svg'

/** Gabarit des pages publiques de compte (connexion, inscription, activation, choix d'espace). */
export function AuthShell({ icon: Icon, title, subtitle, children, wide = false }) {
  const { t } = useTranslation()
  return (
    <div className="grid min-h-screen lg:grid-cols-[1fr_1.1fr]">
      <aside className="bg-navy-glow relative hidden overflow-hidden p-12 text-white lg:sticky lg:top-0 lg:flex lg:h-screen lg:flex-col lg:justify-between">
        <div className="bg-grid-dark pointer-events-none absolute inset-0" aria-hidden />
        <div className="pointer-events-none absolute -top-24 -end-24 size-80 rounded-full bg-brand/20 blur-3xl" aria-hidden />
        <Link to="/" className="relative z-10 w-fit"><Logo /></Link>
        <div className="relative z-10">
          <h1 className="text-4xl font-extrabold leading-tight tracking-tight xl:text-[44px]">
            {t('landing.hero.title1')} <span className="text-gradient-brand">{t('landing.hero.title2')}</span>
          </h1>
          <p className="mt-4 max-w-md text-slate-300">{t('auth.subtitle')}</p>
        </div>
        <img
          src={authWarehouse}
          alt={t('auth.visualAlt')}
          width="560"
          height="380"
          className="relative z-10 -mx-12 -mb-12 block h-auto w-[calc(100%+6rem)] max-w-none"
        />
      </aside>

      <main className="relative flex flex-col bg-gradient-to-b from-white to-slate-50/60 px-6 py-8 sm:px-12">
        <div className="flex items-center justify-between">
          <Link to="/" className="group inline-flex items-center gap-2 text-sm font-semibold text-slate-600 transition-colors hover:text-ink">
            <ArrowLeft className="size-4 transition-transform group-hover:-translate-x-0.5 rtl:rotate-180 rtl:group-hover:translate-x-0.5" aria-hidden /> {t('auth.backHome')}
          </Link>
          <LanguageSwitcher />
        </div>
        <div className={`m-auto w-full animate-fade-up py-10 ${wide ? 'max-w-lg' : 'max-w-sm'}`}>
          <div className="mb-8 lg:hidden"><Logo light={false} /></div>
          {Icon && (
            <span className="mb-6 grid size-12 place-items-center rounded-2xl bg-gradient-to-br from-orange-50 to-brand-soft text-brand shadow-[0_8px_20px_-10px_rgba(242,107,29,.6)] ring-1 ring-orange-200/70">
              <Icon className="size-6" aria-hidden />
            </span>
          )}
          <h2 className="text-[28px] leading-tight font-extrabold tracking-tight">{title}</h2>
          {subtitle && <p className="mt-2 text-slate-500">{subtitle}</p>}
          <div className="mt-8">{children}</div>
        </div>
      </main>
    </div>
  )
}
