import { useTranslation } from 'react-i18next'
import { Globe } from 'lucide-react'
import { LANGUAGES } from '@/i18n'
import { useUiStore } from '@/stores/uiStore'
import { cn } from '@/lib/cn'

/** Sélecteur de langue fr / ar / en ; la préférence est mémorisée (sans donnée personnelle). */
export function LanguageSwitcher({ dark = false, className }) {
  const { t, i18n } = useTranslation()
  const setLanguage = useUiStore((s) => s.setLanguage)

  const change = (code) => {
    setLanguage(code)
    i18n.changeLanguage(code)
  }

  return (
    <label className={cn('relative inline-flex items-center', className)}>
      <span className="sr-only">{t('common.language')}</span>
      <Globe className={cn('pointer-events-none absolute start-2.5 size-4', dark ? 'text-slate-300' : 'text-slate-500')} aria-hidden />
      <select
        value={i18n.language}
        onChange={(e) => change(e.target.value)}
        className={cn(
          'cursor-pointer appearance-none rounded-[10px] border py-2 ps-8 pe-3 text-[13px] font-semibold transition-colors',
          dark ? 'border-white/15 bg-white/5 text-slate-200 hover:bg-white/10 [&>option]:text-ink' : 'border-line bg-white text-slate-600 hover:border-slate-300 hover:bg-slate-50',
        )}
      >
        {LANGUAGES.map((l) => (
          <option key={l.code} value={l.code}>
            {l.name}
          </option>
        ))}
      </select>
    </label>
  )
}
