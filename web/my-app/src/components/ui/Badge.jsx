import { cn } from '@/lib/cn'

/** Pastille de statut colorée (avec point optionnel), reprise des maquettes. */
const TONES = {
  green: 'bg-emerald-50 text-emerald-700 ring-emerald-600/15',
  blue: 'bg-blue-50 text-blue-700 ring-blue-600/15',
  amber: 'bg-amber-50 text-amber-700 ring-amber-600/20',
  red: 'bg-red-50 text-red-700 ring-red-600/15',
  gray: 'bg-slate-100 text-slate-600 ring-slate-500/15',
  orange: 'bg-orange-50 text-orange-700 ring-orange-600/20',
  violet: 'bg-violet-50 text-violet-700 ring-violet-600/15',
}

export function Badge({ tone = 'gray', dot = true, className, children }) {
  return (
    <span className={cn('inline-flex items-center gap-1.5 whitespace-nowrap rounded-full px-2.5 py-1 text-xs font-semibold ring-1 ring-inset', TONES[tone], className)}>
      {dot && <span className="size-1.5 rounded-full bg-current" aria-hidden />}
      {children}
    </span>
  )
}
