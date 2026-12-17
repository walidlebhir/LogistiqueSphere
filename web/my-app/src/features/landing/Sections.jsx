import { useState } from 'react'
import { Link } from 'react-router'
import { useTranslation } from 'react-i18next'
import {
  ArrowRight, Banknote, Box, Building2, Check, Clock, Code, CreditCard, Globe, Layers, MapPin,
  Search, Shuffle, Smartphone, Tag, Truck, Users, Map as MapIcon,
} from 'lucide-react'
import { Button } from '@/components/ui/Button'
import { Avatar } from '@/components/ui/Avatar'
import { Logo } from '@/components/ui/Logo'
import { ProgressBar } from '@/components/ui/ProgressBar'
import { cn } from '@/lib/cn'

/** Petit titre de section orange en pastille. */
function Eyebrow({ children }) {
  return <span className="inline-flex items-center gap-2 rounded-full bg-brand-soft px-3 py-1 text-xs font-semibold text-orange-700 ring-1 ring-inset ring-orange-300/40"><span className="size-1.5 rounded-full bg-brand" aria-hidden />{children}</span>
}

function SectionTitle({ eyebrow, title, text }) {
  return (
    <div className="mx-auto max-w-2xl text-center">
      <Eyebrow>{eyebrow}</Eyebrow>
      <h2 className="mt-4 text-3xl font-extrabold tracking-tight sm:text-[34px]">{title}</h2>
      {text && <p className="mt-4 text-slate-500">{text}</p>}
    </div>
  )
}

/** Les trois applications : Marketplace, Business (mise en avant), Driver. */
export function AppsSection() {
  const { t } = useTranslation()
  const apps = [
    { key: 'marketplace', icon: Globe },
    { key: 'business', icon: Layers, featured: true },
    { key: 'driver', icon: Smartphone },
  ]
  return (
    <section id="features" className="bg-white py-24">
      <div className="mx-auto max-w-7xl px-5">
        <SectionTitle eyebrow={t('landing.apps.eyebrow')} title={t('landing.apps.title')} text={t('landing.apps.text')} />
        <div className="mt-14 grid gap-6 md:grid-cols-3">
          {apps.map(({ key, icon: Icon, featured }) => (
            <article key={key} className={cn('rounded-2xl border p-7 transition-all duration-300 hover:-translate-y-1', featured ? 'bg-navy-glow border-navy text-white shadow-float' : 'border-line bg-white shadow-soft hover:shadow-lift')}>
              <span className={cn('grid size-12 place-items-center rounded-xl text-white', featured ? 'bg-gradient-to-br from-brand-light to-brand-dark shadow-brand' : 'bg-gradient-to-br from-navy-3 to-navy')}>
                <Icon className="size-5" aria-hidden />
              </span>
              <h3 className="mt-6 text-lg font-bold">{t(`landing.apps.${key}.name`)}</h3>
              <p className="mt-1 text-xs font-semibold text-brand">{t(`landing.apps.${key}.for`)}</p>
              <ul className="mt-5 space-y-2.5 text-[13.5px]">
                {['f1', 'f2', 'f3', 'f4'].map((f) => (
                  <li key={f} className="flex gap-2">
                    <Check className="mt-0.5 size-4 shrink-0 text-brand" aria-hidden />
                    <span className={featured ? 'text-slate-200' : 'text-slate-600'}>{t(`landing.apps.${key}.${f}`)}</span>
                  </li>
                ))}
              </ul>
              <a href="#pricing" className="group mt-6 inline-flex items-center gap-1.5 text-[13px] font-semibold text-brand">
                {t('landing.apps.discover')}<ArrowRight className="size-4 transition-transform group-hover:translate-x-1 rtl:rotate-180 rtl:group-hover:-translate-x-1" aria-hidden />
              </a>
            </article>
          ))}
        </div>
      </div>
    </section>
  )
}

/** Bandeau de chiffres clés. */
export function StatsBand() {
  const { t } = useTranslation()
  const stats = [
    { value: '50k+', label: 'parcels', icon: Box },
    { value: '250+', label: 'carriers', icon: Truck },
    { value: '12', label: 'cities', icon: MapPin },
    { value: '96%', label: 'onTime', icon: Clock },
  ]
  return (
    <section className="bg-navy-glow py-14">
      <ul className="mx-auto grid max-w-7xl gap-5 px-5 sm:grid-cols-2 lg:grid-cols-4">
        {stats.map(({ value, label, icon: Icon }) => (
          <li key={label} className="flex items-center gap-4 rounded-2xl border border-white/10 bg-white/[.04] p-5 backdrop-blur transition-colors hover:border-brand/40 hover:bg-white/[.07]">
            <span className="grid size-12 place-items-center rounded-xl border border-brand/40 bg-brand/10 text-brand"><Icon className="size-5" aria-hidden /></span>
            <div>
              <p className="text-3xl font-extrabold text-white" dir="ltr">{value}</p>
              <p className="text-xs text-slate-400">{t(`landing.stats.${label}`)}</p>
            </div>
          </li>
        ))}
      </ul>
    </section>
  )
}

/** Parcours client en quatre étapes. */
export function HowItWorks() {
  const { t } = useTranslation()
  const steps = [
    { n: 1, icon: Search },
    { n: 2, icon: CreditCard },
    { n: 3, icon: MapIcon },
    { n: 4, icon: Check },
  ]
  return (
    <section className="bg-white py-24">
      <div className="mx-auto max-w-7xl px-5">
        <SectionTitle eyebrow={t('landing.how.eyebrow')} title={t('landing.how.title')} text={t('landing.how.text')} />
        <ol className="relative mt-16 grid gap-10 md:grid-cols-4">
          <div className="absolute inset-x-[12%] top-8 hidden border-t-2 border-dashed border-brand/30 md:block" aria-hidden />
          {steps.map(({ n, icon: Icon }) => (
            <li key={n} className="group relative text-center">
              <span className="mx-auto grid size-16 place-items-center rounded-full border-2 border-brand/30 bg-white text-brand shadow-[0_0_0_6px_#fff] transition-all duration-300 group-hover:border-brand group-hover:bg-brand group-hover:text-white group-hover:shadow-[0_0_0_6px_#fff,0_12px_24px_-8px_rgba(242,107,29,.7)]">
                <Icon className="size-6" aria-hidden />
              </span>
              <p className="mt-5 text-[11px] font-bold uppercase tracking-wider text-brand">{t('landing.how.step', { n })}</p>
              <h3 className="mt-1 font-bold">{t(`landing.how.s${n}`)}</h3>
              <p className="mx-auto mt-2 max-w-[240px] text-[13px] text-slate-500">{t(`landing.how.s${n}t`)}</p>
            </li>
          ))}
        </ol>
      </div>
    </section>
  )
}

/** Présentation du TMS pour les transporteurs + aperçu « Tournées du jour ». */
export function TmsSection() {
  const { t } = useTranslation()
  const features = [
    { k: 'f1', icon: Tag },
    { k: 'f2', icon: Shuffle },
    { k: 'f3', icon: Building2 },
    { k: 'f4', icon: Banknote },
    { k: 'f5', icon: Users },
    { k: 'f6', icon: Code },
  ]
  const tours = [
    { name: 'Youssef A.', id: 'T-CASA-07', p: 72, done: 13, total: 18, state: 'ON_TIME' },
    { name: 'Karim M.', id: 'T-RBT-02', p: 100, done: 11, total: 11, state: 'DONE' },
    { name: 'Sara E.', id: 'T-CASA-09', p: 35, done: 6, total: 17, state: 'LATE' },
    { name: 'Hamza B.', id: 'T-MRK-03', p: 54, done: 7, total: 13, state: 'ON_TIME' },
  ]
  const tone = { ON_TIME: 'bg-blue-100 text-blue-700', DONE: 'bg-green-100 text-green-700', LATE: 'bg-amber-100 text-amber-700' }
  return (
    <section id="carriers" className="bg-canvas py-24">
      <div className="mx-auto grid max-w-7xl items-center gap-14 px-5 lg:grid-cols-2">
        <div>
          <Eyebrow>{t('landing.tms.eyebrow')}</Eyebrow>
          <h2 className="mt-4 text-3xl font-extrabold tracking-tight sm:text-[34px]">{t('landing.tms.title')}</h2>
          <p className="mt-4 text-slate-500">{t('landing.tms.text')}</p>
          <ul className="mt-8 grid gap-5 sm:grid-cols-2">
            {features.map(({ k, icon: Icon }) => (
              <li key={k} className="flex gap-3 rounded-xl p-2 transition-colors hover:bg-white">
                <span className="grid size-9 shrink-0 place-items-center rounded-lg bg-brand-soft text-brand ring-1 ring-inset ring-orange-300/40"><Icon className="size-4" aria-hidden /></span>
                <div>
                  <p className="text-[13.5px] font-bold">{t(`landing.tms.${k}`)}</p>
                  <p className="text-xs text-slate-500">{t(`landing.tms.${k}t`)}</p>
                </div>
              </li>
            ))}
          </ul>
          <div className="mt-8 flex flex-wrap gap-3">
            <Link to="/login"><Button variant="dark">{t('landing.tms.becomePartner')}<ArrowRight className="size-4 rtl:rotate-180" aria-hidden /></Button></Link>
            <Link to="/login"><Button variant="outline">{t('landing.tms.seeDemo')}</Button></Link>
            <Link to="/marketplace"><Button variant="outline">{t('catalog.browse')}</Button></Link>
          </div>
        </div>

        <div className="relative">
          <div className="absolute -bottom-6 -end-6 top-10 start-10 rounded-3xl bg-gradient-to-br from-brand-light to-brand-dark" aria-hidden />
          <div className="relative rounded-2xl bg-white p-5 shadow-float ring-1 ring-line">
            <div className="mb-4 flex items-center justify-between">
              <p className="font-bold">{t('landing.tms.toursToday')}</p>
              <span className="rounded-lg bg-navy px-2.5 py-1 text-[11px] font-semibold text-white">{t('landing.tms.today')}</span>
            </div>
            <div className="overflow-x-auto">
              <table className="w-full min-w-[440px] text-[12.5px]">
                <thead>
                  <tr className="text-[10.5px] uppercase tracking-wide text-slate-400">
                    {['colDriver', 'colTour', 'colProgress', 'colStatus'].map((c) => <th key={c} className="pb-2 text-start font-semibold">{t(`landing.tms.${c}`)}</th>)}
                  </tr>
                </thead>
                <tbody>
                  {tours.map((r) => (
                    <tr key={r.id} className="border-t border-line">
                      <td className="py-3"><span className="flex items-center gap-2"><Avatar name={r.name} size="sm" /><b>{r.name}</b></span></td>
                      <td className="font-mono text-[11.5px]" dir="ltr">{r.id}</td>
                      <td className="w-36">
                        <ProgressBar value={r.p} colorClass={r.state === 'DONE' ? 'bg-green-600' : 'bg-brand'} className="h-1.5" />
                        <span className="text-[10.5px] text-slate-500">{r.p}% · {t('landing.tms.stops', { done: r.done, total: r.total })}</span>
                      </td>
                      <td><span className={cn('rounded-full px-2 py-0.5 text-[10.5px] font-semibold', tone[r.state])}>{t(`status.tour.${r.state}`)}</span></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      </div>
    </section>
  )
}

/** Offres d'abonnement Starter / Pro / Entreprise. */
export function PricingSection() {
  const { t } = useTranslation()
  const plans = [
    { key: 'starter', price: '490', features: ['f1', 'f2', 'f3', 'f4'] },
    { key: 'pro', price: '1 490', features: ['f1', 'f2', 'f3', 'f4', 'f5'], featured: true },
    { key: 'enterprise', price: null, features: ['f1', 'f2', 'f3', 'f4'] },
  ]
  return (
    <section id="pricing" className="bg-white py-24">
      <div className="mx-auto max-w-7xl px-5">
        <SectionTitle eyebrow={t('landing.pricing.eyebrow')} title={t('landing.pricing.title')} text={t('landing.pricing.text')} />
        <div className="mt-14 grid items-center gap-6 md:grid-cols-3">
          {plans.map((p) => (
            <article key={p.key} className={cn('rounded-2xl border p-7 transition-all duration-300 hover:-translate-y-1', p.featured ? 'bg-navy-glow relative border-navy py-10 text-white shadow-float ring-2 ring-brand/60' : 'border-line bg-white shadow-soft hover:shadow-lift')}>
              <div className="flex items-center justify-between">
                <h3 className="font-bold">{t(`landing.pricing.${p.key}.name`)}</h3>
                {p.featured && <span className="rounded-full bg-brand-soft px-2.5 py-0.5 text-[11px] font-semibold text-orange-700">● {t('landing.pricing.popular')}</span>}
              </div>
              <p className={cn('mt-1 text-xs', p.featured ? 'text-slate-400' : 'text-slate-500')}>{t(`landing.pricing.${p.key}.for`)}</p>
              <p className="mt-6 text-4xl font-extrabold tracking-tight">
                {p.price ? <><bdi>{p.price}</bdi><small className="ms-1 text-xs font-medium text-slate-400">{t('landing.pricing.perMonth')}</small></> : t('landing.pricing.onQuote')}
              </p>
              <p className="mt-1 text-[11px] text-slate-400">{t('landing.pricing.commission')}</p>
              <ul className="mt-6 space-y-2.5 text-[13px]">
                {p.features.map((f) => (
                  <li key={f} className="flex gap-2"><Check className="mt-0.5 size-4 shrink-0 text-brand" aria-hidden />{t(`landing.pricing.${p.key}.${f}`)}</li>
                ))}
              </ul>
              <Link to="/login" className="mt-8 block">
                <Button variant={p.featured ? 'primary' : 'outline'} className="w-full">{t(`landing.pricing.${p.key}.cta`)}</Button>
              </Link>
            </article>
          ))}
        </div>
      </div>
    </section>
  )
}

/** Appel à l'action final. */
export function CtaBanner() {
  const { t } = useTranslation()
  return (
    <section id="contact" className="bg-white pb-24">
      <div className="mx-auto max-w-7xl px-5">
        <div className="relative flex flex-col items-start justify-between gap-6 overflow-hidden rounded-3xl bg-gradient-to-br from-brand via-brand-light to-orange-400 p-10 text-white shadow-[0_30px_60px_-24px_rgba(242,107,29,.7)] md:flex-row md:items-center md:p-12">
          <div className="pointer-events-none absolute -end-16 -top-16 size-64 rounded-full bg-white/15 blur-2xl" aria-hidden />
          <div className="relative">
            <h2 className="text-2xl font-extrabold tracking-tight sm:text-3xl">{t('landing.cta.title')}</h2>
            <p className="mt-2 max-w-xl text-orange-50">{t('landing.cta.text')}</p>
          </div>
          <div className="relative flex flex-wrap gap-3">
            <Button variant="outline" className="border-white">{t('landing.cta.send')}</Button>
            <Link to="/login"><Button variant="dark">{t('landing.cta.create')}</Button></Link>
          </div>
        </div>
      </div>
    </section>
  )
}

/** Pied de page. */
export function LandingFooter() {
  const { t } = useTranslation()
  const [year] = useState(() => new Date().getFullYear())
  const cols = [
    { title: 'product', links: ['Marketplace', 'Business', 'Driver', 'API'] },
    { title: 'company', links: ['about', 'careers', 'press', 'contact'].map((k) => (k === 'contact' ? t('landing.menu.contact') : t(`landing.footer.${k}`))) },
    { title: 'resources', links: ['help', 'apiDocs', 'status', 'blog'].map((k) => t(`landing.footer.${k}`)) },
  ]
  return (
    <footer className="bg-navy-glow text-slate-400">
      <div className="mx-auto grid max-w-7xl gap-10 px-5 py-14 md:grid-cols-[1.4fr_1fr_1fr_1fr_1.3fr]">
        <div>
          <Logo />
          <p className="mt-4 max-w-xs text-[13px]">{t('landing.footer.tagline')}</p>
        </div>
        {cols.map((c) => (
          <div key={c.title}>
            <p className="mb-3 text-[13px] font-bold text-white">{t(`landing.footer.${c.title}`)}</p>
            <ul className="space-y-2 text-[13px]">{c.links.map((l) => <li key={l}><a href="#top" className="transition-colors hover:text-white">{l}</a></li>)}</ul>
          </div>
        ))}
        <div>
          <p className="mb-3 text-[13px] font-bold text-white">{t('landing.footer.newsletter')}</p>
          <form className="flex rounded-[10px] border border-white/15 bg-white/5 p-1 transition-colors focus-within:border-brand/60" onSubmit={(e) => e.preventDefault()}>
            <label className="flex-1">
              <span className="sr-only">{t('landing.footer.email')}</span>
              <input type="email" placeholder={t('landing.footer.email')} className="w-full bg-transparent px-2 text-[13px] text-white outline-none placeholder:text-slate-500" />
            </label>
            <Button size="sm" type="submit">OK</Button>
          </form>
        </div>
      </div>
      <div className="border-t border-white/10">
        <div className="mx-auto flex max-w-7xl flex-wrap justify-between gap-3 px-5 py-5 text-xs">
          <p>{t('landing.footer.rights', { year })}</p>
          <p className="flex gap-4">
            <a href="#top" className="hover:text-white">{t('landing.footer.legal')}</a>
            <a href="#top" className="hover:text-white">{t('landing.footer.privacy')}</a>
            <a href="#top" className="hover:text-white">{t('landing.footer.terms')}</a>
          </p>
        </div>
      </div>
    </footer>
  )
}
