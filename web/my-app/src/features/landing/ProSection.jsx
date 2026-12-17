import { Link } from 'react-router'
import { useTranslation } from 'react-i18next'
import { ArrowRight, BookUser, Building2, Code, Factory, FileSpreadsheet, Globe2, LayoutDashboard, ShoppingCart, Ship, Users, Wallet } from 'lucide-react'
import { Button } from '@/components/ui/Button'

/** Segments de clientèle professionnelle (BusinessTypes côté serveur, hors « Autre »). */
const SEGMENTS = [
  { k: 'COMPANY', icon: Building2 },
  { k: 'ECOMMERCE', icon: ShoppingCart },
  { k: 'IMPORT_EXPORT_AGENT', icon: Globe2 },
  { k: 'FREIGHT_FORWARDER', icon: Ship },
  { k: 'INDUSTRIAL', icon: Factory },
]

/** Services de l'espace pro, alignés sur les cas d'usage de la spec 03 (US-B2B-01 à 08). */
const SERVICES = [
  { k: 'import', icon: FileSpreadsheet },
  { k: 'recipients', icon: BookUser },
  { k: 'team', icon: Users },
  { k: 'api', icon: Code },
  { k: 'cod', icon: Wallet },
  { k: 'dashboard', icon: LayoutDashboard },
]

/**
 * Section « Professionnels » du site vitrine : offre dédiée aux entreprises, e-commerçants,
 * agents import / export, transitaires et industriels, avec accès à l'inscription pro séparée.
 */
export function ProSection() {
  const { t } = useTranslation()
  return (
    <section id="pro" className="bg-gradient-to-b from-white via-canvas/60 to-white py-24">
      <div className="mx-auto max-w-7xl px-5">
        <div className="mx-auto max-w-3xl text-center">
          <span className="inline-flex items-center gap-2 rounded-full bg-brand-soft px-3 py-1 text-xs font-semibold text-orange-700 ring-1 ring-inset ring-orange-300/40"><span className="size-1.5 rounded-full bg-brand" aria-hidden />{t('landing.pro.eyebrow')}</span>
          <h2 className="mt-4 text-3xl font-extrabold tracking-tight sm:text-[34px]">{t('landing.pro.title')}</h2>
          <p className="mt-4 text-slate-500">{t('landing.pro.text')}</p>
        </div>

        <ul className="mt-10 grid gap-3 sm:grid-cols-2 lg:grid-cols-5">
          {SEGMENTS.map(({ k, icon: Icon }) => (
            <li key={k} className="group rounded-2xl border border-line bg-white p-5 text-center shadow-soft transition-all duration-300 hover:-translate-y-1 hover:border-orange-200 hover:shadow-lift">
              <span className="mx-auto grid size-12 place-items-center rounded-xl bg-gradient-to-br from-navy-3 to-navy text-white transition-colors group-hover:from-brand-light group-hover:to-brand-dark"><Icon className="size-5" aria-hidden /></span>
              <p className="mt-3 text-[14px] font-bold">{t(`status.businessType.${k}`)}</p>
              <p className="mt-1 text-xs text-slate-500">{t(`landing.pro.seg.${k}`)}</p>
            </li>
          ))}
        </ul>

        <div className="bg-navy-glow mt-12 grid items-center gap-10 rounded-3xl p-8 text-slate-300 shadow-float sm:p-12 lg:grid-cols-[1.4fr_1fr]">
          <ul className="grid gap-6 sm:grid-cols-2">
            {SERVICES.map(({ k, icon: Icon }) => (
              <li key={k} className="flex gap-3">
                <span className="grid size-9 shrink-0 place-items-center rounded-lg bg-gradient-to-br from-brand-light to-brand-dark text-white shadow-brand"><Icon className="size-4" aria-hidden /></span>
                <div>
                  <p className="text-[13.5px] font-bold text-white">{t(`landing.pro.s.${k}`)}</p>
                  <p className="text-xs">{t(`landing.pro.s.${k}t`)}</p>
                </div>
              </li>
            ))}
          </ul>
          <div className="rounded-2xl border border-white/10 bg-white/[.06] p-6 backdrop-blur">
            <p className="text-xl font-extrabold text-white">{t('landing.pro.ctaTitle')}</p>
            <p className="mt-2 text-sm">{t('landing.pro.ctaText')}</p>
            <div className="mt-6 flex flex-wrap gap-3">
              <Link to="/pro/inscription"><Button>{t('landing.pro.cta')}<ArrowRight className="size-4 rtl:rotate-180" aria-hidden /></Button></Link>
              <Link to="/login"><Button variant="outline">{t('landing.pro.login')}</Button></Link>
            </div>
          </div>
        </div>
      </div>
    </section>
  )
}
