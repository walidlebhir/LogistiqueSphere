import { useEffect, useState } from 'react'
import { useSearchParams } from 'react-router'
import { useTranslation } from 'react-i18next'
import { MapPin, RotateCcw, ShieldCheck } from 'lucide-react'
import { PageHeader } from '@/components/ui/PageHeader'
import { Button } from '@/components/ui/Button'
import { Pager } from '@/components/ui/Pager'
import { SearchInput } from '@/components/ui/Toolbar'
import { EmptyState, ErrorState, Skeleton } from '@/components/ui/States'
import { useDebounce } from '@/lib/useDebounce'
import { useCatalogSearch } from './api'
import { CarrierCard } from './components'

const SERVICE_TYPES = ['EXPRESS', 'STANDARD', 'RELAY', 'PICKUP', 'FREIGHT', 'SPECIALIZED']
const SORTS = ['RATING', 'DELAY', 'NAME']
const OPTIONS = ['homePickup', 'relayDropoff', 'cod']
const PAGE_SIZE = 12

/**
 * Marketplace des entreprises de livraison (spec 01 US-VIS-01 à 03, spec 02 US-CLI-04, spec 03).
 * Les critères vivent dans l'URL (?city=Rabat&cod=true…) : partageables, et conservés au retour de la
 * connexion (US-VIS-04 CA1). `basePath` : /marketplace (public) ou /pro/carriers (espace pro).
 */
export default function CatalogPage({ basePath = '/marketplace', embedded = false }) {
  const { t } = useTranslation()
  const [params, setParams] = useSearchParams()
  const [text, setText] = useState(params.get('q') ?? '')
  const [city, setCity] = useState(params.get('city') ?? '')
  const q = useDebounce(text.trim(), 350)
  const debouncedCity = useDebounce(city.trim(), 350)

  /** Met à jour un critère dans l'URL ; tout changement de filtre revient à la première page. */
  const setParam = (key, value) =>
    setParams((prev) => {
      const next = new URLSearchParams(prev)
      if (value === '' || value == null || value === false) next.delete(key)
      else next.set(key, String(value))
      if (key !== 'page') next.delete('page')
      return next
    }, { replace: true })

  // Saisie libre : l'URL n'est mise à jour qu'après la pause de frappe (une requête par recherche).
  useEffect(() => {
    if ((params.get('q') ?? '') !== q) setParam('q', q)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [q])
  useEffect(() => {
    if ((params.get('city') ?? '') !== debouncedCity) setParam('city', debouncedCity)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [debouncedCity])

  const query = {
    q: params.get('q') || undefined,
    city: params.get('city') || undefined,
    serviceType: params.get('serviceType') || undefined,
    homePickup: params.get('homePickup') === 'true' || undefined,
    relayDropoff: params.get('relayDropoff') === 'true' || undefined,
    cod: params.get('cod') === 'true' || undefined,
    minRating: params.get('minRating') || undefined,
    sort: params.get('sort') || 'RATING',
    page: Number(params.get('page') ?? 0),
    size: PAGE_SIZE,
  }
  const result = useCatalogSearch(query)
  const hasFilters = [...params.keys()].some((k) => !['sort', 'page'].includes(k))

  const reset = () => {
    setText('')
    setCity('')
    setParams(new URLSearchParams(), { replace: true })
  }

  const filters = (
    <aside className="card h-fit space-y-5 lg:sticky lg:top-24" aria-label={t('catalog.filters')}>
      <label className="block">
        <span className="label">{t('catalog.city')}</span>
        <span className="flex items-center gap-2 rounded-[10px] border border-line bg-white px-3 py-2 focus-within:border-brand">
          <MapPin className="size-4 shrink-0 text-slate-400" aria-hidden />
          <input className="w-full bg-transparent text-[13px] outline-none" value={city} onChange={(e) => setCity(e.target.value)}
            placeholder={t('catalog.cityPlaceholder')} />
        </span>
      </label>
      <label className="block">
        <span className="label">{t('catalog.serviceTypeLabel')}</span>
        <select className="input" value={params.get('serviceType') ?? ''} onChange={(e) => setParam('serviceType', e.target.value)}>
          <option value="">{t('common.all')}</option>
          {SERVICE_TYPES.map((s) => <option key={s} value={s}>{t(`catalog.serviceType.${s}`)}</option>)}
        </select>
      </label>
      <fieldset>
        <legend className="label">{t('catalog.options')}</legend>
        <div className="space-y-2">
          {OPTIONS.map((o) => (
            <label key={o} className="flex items-center gap-2 text-[13px]">
              <input type="checkbox" className="size-4 accent-brand" checked={params.get(o) === 'true'}
                onChange={(e) => setParam(o, e.target.checked)} />
              {t(`catalog.${o}`)}
            </label>
          ))}
        </div>
      </fieldset>
      <label className="block">
        <span className="label">{t('catalog.minRating')}</span>
        <select className="input" value={params.get('minRating') ?? ''} onChange={(e) => setParam('minRating', e.target.value)}>
          <option value="">{t('catalog.anyRating')}</option>
          {[4.5, 4, 3].map((r) => <option key={r} value={r}>{t('catalog.atLeast', { value: r })}</option>)}
        </select>
      </label>
      {hasFilters && (
        <Button variant="outline" size="sm" className="w-full" onClick={reset}><RotateCcw className="size-3.5" aria-hidden />{t('catalog.reset')}</Button>
      )}
    </aside>
  )

  return (
    <>
      {embedded ? (
        <PageHeader title={t('catalog.title')} subtitle={t('catalog.subtitle')} />
      ) : (
        <section className="bg-navy-glow relative overflow-hidden pb-12 pt-10 text-white">
          <div className="bg-grid-dark pointer-events-none absolute inset-0" aria-hidden />
          <div className="relative mx-auto max-w-7xl animate-fade-up px-5">
            <h1 className="text-3xl font-extrabold tracking-tight sm:text-4xl">{t('catalog.title')}</h1>
            <p className="mt-2 max-w-2xl text-slate-300">{t('catalog.subtitle')}</p>
          </div>
        </section>
      )}
      <div className={embedded ? '' : 'mx-auto max-w-7xl px-5 py-8'}>
        <div className="grid gap-6 lg:grid-cols-[260px_1fr]">
          {filters}
          <div className="min-w-0">
            <div className="mb-4 flex flex-wrap items-center gap-3">
              <SearchInput value={text} onChange={setText} placeholder={t('catalog.searchPlaceholder')} className="min-w-56 flex-1" />
              <label className="flex items-center gap-2 text-[13px] text-slate-500">
                {t('catalog.sortBy')}
                <select className="input w-auto py-2" value={query.sort} onChange={(e) => setParam('sort', e.target.value)}>
                  {SORTS.map((s) => <option key={s} value={s}>{t(`catalog.sort.${s}`)}</option>)}
                </select>
              </label>
            </div>
            {result.isPending ? (
              <ul className="grid gap-4 md:grid-cols-2">{[1, 2, 3, 4].map((i) => <li key={i}><Skeleton className="h-56" /></li>)}</ul>
            ) : result.isError ? (
              <div className="card"><ErrorState error={result.error} onRetry={result.refetch} /></div>
            ) : result.data.content.length === 0 ? (
              <div className="card"><EmptyState message={t('catalog.empty')} action={hasFilters && <Button variant="outline" size="sm" onClick={reset}>{t('catalog.reset')}</Button>} /></div>
            ) : (
              <>
                <p className="mb-3 text-[13px] text-slate-500" aria-live="polite">{t('common.results', { count: result.data.totalElements })}</p>
                <ul className="grid gap-4 md:grid-cols-2">
                  {result.data.content.map((c) => (
                    <CarrierCard key={c.id} carrier={c} to={`${basePath}/${c.id}${params.size ? `?${params}` : ''}`} />
                  ))}
                </ul>
                <Pager page={result.data.page} totalPages={result.data.totalPages} total={result.data.totalElements} onChange={(p) => setParam('page', p)} />
              </>
            )}
            <p className="mt-6 flex items-start gap-2 text-xs text-slate-500">
              <ShieldCheck className="size-4 shrink-0 text-green-600" aria-hidden />{t('catalog.trustNote')}
            </p>
          </div>
        </div>
      </div>
    </>
  )
}
