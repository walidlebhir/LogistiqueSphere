import { useTranslation } from 'react-i18next'
import { cn } from '@/lib/cn'

/** Indicateur clé : libellé, valeur, unité, variation vs mois dernier et icône teintée. */
const ICON_TONES = {
  blue: 'bg-gradient-to-br from-blue-50 to-blue-100 text-blue-600 ring-blue-600/10',
  orange: 'bg-gradient-to-br from-orange-50 to-brand-soft text-brand ring-orange-600/10',
  green: 'bg-gradient-to-br from-emerald-50 to-emerald-100 text-emerald-600 ring-emerald-600/10',
  amber: 'bg-gradient-to-br from-amber-50 to-amber-100 text-amber-600 ring-amber-600/10',
  red: 'bg-gradient-to-br from-red-50 to-red-100 text-red-600 ring-red-600/10',
}

export function KpiCard({ label, value, unit, delta, deltaUnit = '%', foot, icon: Icon, tone = 'blue', compact = false }) {
  const { t } = useTranslation()
  const up = delta >= 0
  return (
    <div className={cn('card card-hover relative flex gap-3 overflow-hidden', compact ? 'items-center p-4' : 'flex-col')}>
      <div className={cn('flex items-start justify-between gap-3', compact && 'order-2 flex-1 flex-col items-start justify-center gap-0.5')}>
        <p className="text-[13px] font-medium text-slate-500">{label}</p>
        {!compact && Icon && (
          <span className={cn('grid size-10 place-items-center rounded-xl ring-1 ring-inset', ICON_TONES[tone])}>
            <Icon className="size-5" aria-hidden />
          </span>
        )}
        {compact && (
          <p className="tabular font-display [font-feature-settings:normal] text-xl font-bold tracking-[-0.02em]" dir="ltr">
            {value}
          </p>
        )}
      </div>
      {compact && Icon && (
        <span className={cn('order-1 grid size-10 shrink-0 place-items-center rounded-xl ring-1 ring-inset', ICON_TONES[tone])}>
          <Icon className="size-5" aria-hidden />
        </span>
      )}
      {!compact && (
        <>
          <p className="tabular font-display [font-feature-settings:normal] text-[28px] leading-tight font-bold tracking-[-0.02em] text-ink">
            <bdi>{value}</bdi>
            {unit && <small className="ms-1 text-sm font-semibold text-slate-500">{unit}</small>}
          </p>
          {delta != null ? (
            <p className="text-xs">
              <span className={cn('inline-flex items-center gap-1 rounded-md px-1.5 py-0.5 font-semibold', up ? 'bg-emerald-50 text-emerald-700' : 'bg-red-50 text-red-700')}>
                {up ? '▲' : '▼'} <bdi>{Math.abs(delta).toLocaleString()}{deltaUnit}</bdi>
              </span>{' '}
              <span className="text-slate-500">{t('common.vsLastMonth')}</span>
            </p>
          ) : (
            foot && <p className="text-xs text-slate-500">{foot}</p>
          )}
        </>
      )}
    </div>
  )
}
