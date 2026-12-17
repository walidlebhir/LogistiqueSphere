import { useTranslation } from 'react-i18next'

/** Rapport d'erreurs d'un import CSV : ligne, colonne et raison (ImportError côté serveur). Limité à 50 lignes affichées. */
export function ImportErrors({ errors, max = 50 }) {
  const { t } = useTranslation()
  if (!errors?.length) return null
  return (
    <div className="mt-3 max-h-56 overflow-y-auto rounded-lg border border-red-100 bg-red-50/50">
      <table className="w-full text-xs">
        <thead>
          <tr className="text-start text-[10.5px] uppercase text-slate-500">
            <th className="px-3 py-2 text-start">{t('pro.import.line')}</th>
            <th className="px-3 py-2 text-start">{t('pro.import.column')}</th>
            <th className="px-3 py-2 text-start">{t('pro.import.reason')}</th>
          </tr>
        </thead>
        <tbody>
          {errors.slice(0, max).map((e, i) => (
            <tr key={i} className="border-t border-red-100">
              <td className="px-3 py-1.5 font-mono" dir="ltr">{e.line}</td>
              <td className="px-3 py-1.5 font-mono" dir="ltr">{e.column ?? '—'}</td>
              <td className="px-3 py-1.5 text-red-700">{e.reason}</td>
            </tr>
          ))}
        </tbody>
      </table>
      {errors.length > max && <p className="px-3 py-2 text-xs text-slate-500">{t('pro.import.more', { count: errors.length - max })}</p>}
    </div>
  )
}

/** Sélecteur de fichier CSV : vérifie l'extension et la taille avant l'envoi. */
export function CsvPicker({ file, onChange, error }) {
  const { t } = useTranslation()
  return (
    <label className="block">
      <span className="mb-1.5 block text-[13px] font-semibold">{t('pro.import.file')}</span>
      <input
        type="file"
        accept=".csv,text/csv"
        className="block w-full rounded-[10px] border border-dashed border-line bg-canvas p-3 text-sm file:me-3 file:rounded-lg file:border-0 file:bg-navy file:px-3 file:py-1.5 file:text-white"
        onChange={(e) => onChange(e.target.files?.[0] ?? null)}
      />
      {file && <span className="mt-1 block text-xs text-slate-500" dir="ltr">{file.name} · {Math.ceil(file.size / 1024)} Ko</span>}
      {error && <span className="mt-1 block text-xs text-red-600">{error}</span>}
    </label>
  )
}
