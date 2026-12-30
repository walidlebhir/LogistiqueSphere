import { useRef, useState } from 'react'
import { useNavigate } from 'react-router'
import { useTranslation } from 'react-i18next'
import { ArrowRight, Check, MapPin, Navigation, Search, ShieldCheck, Smartphone, Tag } from 'lucide-react'
import { Button } from '@/components/ui/Button'
import { cn } from '@/lib/cn'
// Illustration SVG originale du projet (aucune licence tierce).
import heroPort from '@/assets/illustrations/hero-port.svg'

/**
 * En-tête principal : accroche animée, formulaire de comparaison / suivi, visuel logistique.
 * Animations : halos « aurora », projecteur qui suit la souris, apparition en cascade,
 * légère inclinaison 3D du visuel et bandeau des villes desservies.
 * Toutes sont désactivées si l'utilisateur a demandé à réduire les animations (index.css).
 */
export function Hero() {
  const { t } = useTranslation()
  const [tab, setTab] = useState('compare')
  const navigate = useNavigate()
  const ref = useRef(null)

  // Variables CSS mises à jour sans re-rendu React : position du projecteur et inclinaison du visuel.
  const onPointerMove = (e) => {
    const el = ref.current
    if (!el || e.pointerType !== 'mouse') return
    const r = el.getBoundingClientRect()
    const x = (e.clientX - r.left) / r.width
    const y = (e.clientY - r.top) / r.height
    el.style.setProperty('--mx', `${x * 100}%`)
    el.style.setProperty('--my', `${y * 100}%`)
    el.style.setProperty('--ry', `${(x - 0.5) * 6}deg`)
    el.style.setProperty('--rx', `${(0.5 - y) * 6}deg`)
  }
  const onPointerLeave = () => {
    ref.current?.style.setProperty('--ry', '0deg')
    ref.current?.style.setProperty('--rx', '0deg')
  }

  return (
    <section
      id="top"
      ref={ref}
      onPointerMove={onPointerMove}
      onPointerLeave={onPointerLeave}
      className="bg-navy-glow relative isolate overflow-hidden pb-24 text-white [--mx:70%] [--my:30%] [--rx:0deg] [--ry:0deg]"
    >
      {/* Halos lumineux animés (effet « aurora ») */}
      <div className="pointer-events-none absolute inset-0 -z-10 overflow-hidden" aria-hidden>
        <div className="absolute -top-40 end-[-10%] size-[620px] animate-aurora rounded-full bg-brand/20 blur-[120px]" />
        <div className="absolute top-1/3 start-[-15%] size-[560px] animate-aurora rounded-full bg-blue-500/15 blur-[120px] [animation-delay:-6s]" />
        <div className="absolute bottom-[-20%] start-1/3 size-[480px] animate-aurora rounded-full bg-indigo-500/10 blur-[110px] [animation-delay:-12s]" />
      </div>
      <div className="bg-grid-dark pointer-events-none absolute inset-0 -z-10" aria-hidden />
      {/* Projecteur qui suit la souris */}
      <div
        className="pointer-events-none absolute inset-0 -z-10 transition-opacity duration-500"
        style={{ background: 'radial-gradient(520px circle at var(--mx) var(--my), rgb(242 107 29 / 0.13), transparent 65%)' }}
        aria-hidden
      />
      {/* Bloc orange décoratif en bas à droite, comme la maquette */}
      <div className="absolute -bottom-10 end-0 -z-10 h-48 w-[55%] origin-bottom-right animate-fade-in bg-gradient-to-r from-brand to-brand-light [animation-delay:700ms] [clip-path:polygon(18%_45%,100%_0,100%_100%,0_100%)] rtl:[clip-path:polygon(0_0,82%_45%,100%_100%,0_100%)]" aria-hidden />

      <div className="relative mx-auto grid max-w-7xl gap-12 px-5 pt-14 lg:grid-cols-[1.05fr_1fr] lg:pt-20">
        <div className="min-w-0">
          <span className="inline-flex max-w-full animate-fade-up flex-wrap items-center gap-2 rounded-2xl border border-white/15 bg-white/5 py-1 ps-1 pe-3 text-xs font-medium backdrop-blur sm:rounded-full">
            <span className="rounded-full bg-gradient-to-r from-brand to-brand-light px-2 py-0.5 text-[10.5px] font-bold text-white">{t('landing.hero.eyebrowLive')}</span>
            <span className="relative flex size-2" aria-hidden><span className="absolute inline-flex size-full animate-ping rounded-full bg-brand opacity-60" /><span className="relative inline-flex size-2 rounded-full bg-brand" /></span>
            {t('landing.hero.badge')}
          </span>

          <h1 className="mt-6 text-4xl font-bold leading-[1.06] tracking-[-0.025em] sm:text-5xl lg:text-[58px]">
            <span className="block overflow-hidden pb-1">
              <span className="block animate-reveal [animation-delay:120ms]">{t('landing.hero.title1')}</span>
            </span>
            <span className="block overflow-hidden pb-2">
              <span className="text-gradient-brand block animate-reveal [animation-delay:280ms]">{t('landing.hero.title2')}</span>
            </span>
          </h1>
          <p className="mt-5 max-w-xl animate-fade-up text-[16px] leading-relaxed text-slate-300 [animation-delay:420ms]">{t('landing.hero.text')}</p>

          <div id="track" className="relative mt-8 max-w-xl scroll-mt-24 animate-fade-up [animation-delay:560ms]">
            {/* Liseré lumineux autour de la carte de recherche */}
            <div className="absolute -inset-px rounded-[18px] bg-gradient-to-r from-brand/70 via-white/30 to-blue-400/50 opacity-80 blur-[2px]" aria-hidden />
            <div className="relative rounded-2xl bg-white p-4 text-ink shadow-float">
              <div role="tablist" className="mb-3 flex gap-2 text-[12.5px] font-semibold">
                {['compare', 'track'].map((k) => (
                  <button
                    key={k}
                    type="button"
                    role="tab"
                    aria-selected={tab === k}
                    onClick={() => setTab(k)}
                    className={cn('flex items-center gap-1.5 rounded-full px-3 py-1.5 transition-colors', tab === k ? 'bg-brand-soft text-brand' : 'text-slate-500 hover:bg-slate-100 hover:text-ink')}
                  >
                    {k === 'compare' ? <Tag className="size-3.5" aria-hidden /> : <Search className="size-3.5" aria-hidden />}
                    {t(k === 'compare' ? 'landing.hero.tabCompare' : 'landing.hero.tabTrack')}
                  </button>
                ))}
              </div>
              {tab === 'compare' ? (
                <form key="compare" className="grid animate-fade-in gap-2 sm:grid-cols-[1fr_1fr_0.8fr_auto]" onSubmit={(e) => (e.preventDefault(), navigate('/login'))}>
                  {[
                    ['from', 'Casablanca'],
                    ['to', 'Marrakech'],
                    ['weight', '4,5 kg'],
                  ].map(([k, v]) => (
                    <label key={k} className="rounded-lg border border-transparent bg-canvas px-3 py-2 transition-colors hover:bg-slate-100 focus-within:border-brand/40 focus-within:bg-white">
                      <span className="block text-[10.5px] font-semibold uppercase tracking-wide text-slate-400">{t(`landing.hero.${k}`)}</span>
                      <input defaultValue={v} className="w-full bg-transparent text-sm font-semibold outline-none" />
                    </label>
                  ))}
                  <Button type="submit" className="btn-shine group h-full">
                    {t('landing.hero.cta')}
                    <ArrowRight className="size-4 transition-transform group-hover:translate-x-0.5 rtl:rotate-180 rtl:group-hover:-translate-x-0.5" aria-hidden />
                  </Button>
                </form>
              ) : (
                <form key="track" className="flex animate-fade-in flex-wrap gap-2" onSubmit={(e) => { e.preventDefault(); navigate('/marketplace/tracking', { state: { trackingNumber: new FormData(e.currentTarget).get('trackingNumber') } }) }}>
                  <label className="flex-1">
                    <span className="sr-only">{t('landing.hero.trackPlaceholder')}</span>
                    <input name="trackingNumber" required maxLength={32} className="input font-mono" dir="ltr" placeholder="LS123456789012" />
                  </label>
                  <Button type="submit" className="btn-shine">{t('landing.hero.trackCta')}</Button>
                </form>
              )}
            </div>
          </div>

          <ul className="mt-6 flex animate-fade-up flex-wrap gap-x-6 gap-y-2 text-xs text-slate-300 [animation-delay:700ms]">
            <li className="flex items-center gap-1.5"><ShieldCheck className="size-4 text-brand" aria-hidden />{t('landing.hero.trust1')}</li>
            <li className="flex items-center gap-1.5"><ShieldCheck className="size-4 text-brand" aria-hidden />{t('landing.hero.trust2')}</li>
            <li className="flex items-center gap-1.5"><Smartphone className="size-4 text-brand" aria-hidden />{t('landing.hero.trust3')}</li>
          </ul>

          <CitiesMarquee />
        </div>

        <HeroVisual />
      </div>
    </section>
  )
}

/** Bandeau défilant des villes desservies (pause au survol). */
function CitiesMarquee() {
  const { t } = useTranslation()
  const cities = t('landing.hero.cities').split(',')
  return (
    <div className="mt-10 max-w-xl animate-fade-up [animation-delay:840ms]">
      <p className="mb-3 text-[11px] font-semibold uppercase tracking-[.12em] text-slate-400">{t('landing.hero.citiesLabel')}</p>
      <div className="mask-fade-x overflow-hidden" dir="ltr">
        <ul className="marquee-track flex w-max animate-marquee gap-3" aria-label={t('landing.hero.citiesLabel')}>
          {[...cities, ...cities].map((c, i) => (
            <li
              key={i}
              aria-hidden={i >= cities.length || undefined}
              className="flex items-center gap-1.5 whitespace-nowrap rounded-full border border-white/10 bg-white/[.04] px-3 py-1.5 text-[12.5px] font-medium text-slate-200 backdrop-blur"
            >
              <MapPin className="size-3.5 text-brand" aria-hidden />
              <bdi>{c}</bdi>
            </li>
          ))}
        </ul>
      </div>
    </div>
  )
}

/** Visuel logistique (port à conteneurs, portiques, camion) avec cartes flottantes de suivi, paiement et chauffeur. */
function HeroVisual() {
  const { t } = useTranslation()
  const steps = [
    { label: t('landing.hero.step1'), done: true },
    { label: t('landing.hero.step2'), done: true },
    { label: t('landing.hero.step3'), done: true, current: true },
    { label: t('landing.hero.step4'), done: false },
  ]
  return (
    <div className="relative mx-auto w-full min-w-0 max-w-xl animate-pop self-center [animation-delay:300ms] lg:max-w-none">
      {/* Halo derrière l'illustration */}
      <div className="absolute inset-6 -z-10 rounded-[32px] bg-gradient-to-br from-brand/40 to-blue-500/30 blur-3xl" aria-hidden />
      <div className="transition-transform duration-300 ease-out [transform:perspective(1200px)_rotateX(var(--rx))_rotateY(var(--ry))]">
        <img
          src={heroPort}
          alt={t('landing.hero.visualAlt')}
          width="640"
          height="520"
          fetchPriority="high"
          className="block h-auto w-full rounded-[28px] shadow-2xl ring-1 ring-white/15"
        />
      </div>

      {/* Suivi colis */}
      <div className="absolute top-4 end-3 hidden w-64 animate-float rounded-xl border border-white/60 bg-white/95 p-4 text-ink shadow-float backdrop-blur sm:block xl:-end-4" aria-hidden>
        <div className="flex items-center justify-between gap-2">
          <div>
            <p className="text-[10px] text-slate-400">{t('landing.hero.trackCard')}</p>
            <p className="font-mono text-xs font-bold" dir="ltr">LS-2026-004812</p>
          </div>
          <span className="rounded-full bg-brand-soft px-2 py-0.5 text-[10px] font-semibold text-brand">{t('landing.hero.onTour')}</span>
        </div>
        <ul className="mt-3 space-y-2.5">
          {steps.map((s, i) => (
            <li key={s.label} className="flex animate-fade-up items-center gap-2 text-[11px] font-semibold" style={{ animationDelay: `${900 + i * 150}ms` }}>
              <span className={cn('relative grid size-4 place-items-center rounded-full', s.done ? (s.current ? 'bg-brand' : 'bg-green-600') : 'bg-slate-200')}>
                {s.current && <span className="absolute inset-0 animate-ping rounded-full bg-brand/50" />}
                {s.done && <Check className="relative size-2.5 text-white" />}
              </span>
              <span className={s.done ? '' : 'text-slate-400'}>{s.label}</span>
            </li>
          ))}
        </ul>
      </div>

      {/* Chauffeur en route : barre de progression animée */}
      <div className="absolute top-[46%] -start-6 hidden w-56 animate-float rounded-xl border border-white/60 bg-white/95 p-3.5 text-ink shadow-float backdrop-blur [animation-delay:-1.5s] lg:block" aria-hidden>
        <div className="flex items-center gap-2.5">
          <span className="grid size-8 place-items-center rounded-lg bg-gradient-to-br from-brand-light to-brand-dark text-white shadow-brand">
            <Navigation className="size-4" />
          </span>
          <div className="min-w-0">
            <p className="flex items-center gap-1.5 text-xs font-bold">
              <span className="size-1.5 animate-pulse rounded-full bg-emerald-500" />
              {t('landing.hero.liveTitle')}
            </p>
            <p className="truncate text-[10px] text-slate-500">{t('landing.hero.liveEta')}</p>
          </div>
        </div>
        <div className="mt-3 h-1.5 overflow-hidden rounded-full bg-slate-100">
          <div className="h-full rounded-full bg-gradient-to-r from-brand to-brand-light [animation:progress-loop_4s_ease-in-out_infinite_alternate]" />
        </div>
      </div>

      {/* Paiement sécurisé */}
      <div className="absolute -bottom-10 start-3 hidden animate-float items-center gap-3 rounded-xl border border-white/60 bg-white/95 p-3 text-ink shadow-float backdrop-blur [animation-delay:-3s] sm:flex lg:-start-8" aria-hidden>
        <span className="grid size-8 place-items-center rounded-lg bg-green-50 text-green-600"><ShieldCheck className="size-4" /></span>
        <div>
          <p className="text-xs font-bold">{t('landing.hero.securePay')}</p>
          <p className="text-[10px] text-slate-500">{t('landing.hero.securePayText')}</p>
        </div>
      </div>
    </div>
  )
}
