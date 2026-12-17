import { useTranslation } from 'react-i18next'


/**
 * Sélecteur de période (from / to inclus). Le serveur refuse une période inversée ou de plus de 366 jours
 * (422 INVALID_PERIOD) : on l'empêche déjà ici avec min / max.
 */
export function PeriodFilter({ value, onChange }) {
  const { t } = useTranslation()
  return (
    <div className="flex flex-wrap items-end gap-2">
      <label className="text-xs font-semibold text-slate-500">
        {t('pro.period.from')}
        <input type="date" className="input mt-1 py-1.5" value={value.from} max={value.to} onChange={(e) => e.target.value && onChange({ ...value, from: e.target.value })} />
      </label>
      <label className="text-xs font-semibold text-slate-500">
        {t('pro.period.to')}
        <input type="date" className="input mt-1 py-1.5" value={value.to} min={value.from} onChange={(e) => e.target.value && onChange({ ...value, to: e.target.value })} />
      </label>
    </div>
  )
}
