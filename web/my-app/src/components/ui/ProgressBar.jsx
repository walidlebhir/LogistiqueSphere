import { cn } from '@/lib/cn'

/**
 * Jauge horizontale (quotas, progression). Couleur automatique selon le taux
 * (bleu < 75 % ≤ orange < 90 % ≤ rouge), ou imposée par `colorClass` / `color`.
 */
export function ProgressBar({ value, max = 100, className, colorClass, color }) {
  const pct = Math.min(100, Math.round((value / max) * 100))
  const auto = pct >= 90 ? 'bg-red-600' : pct >= 75 ? 'bg-brand' : 'bg-blue-600'
  return (
    <div className={cn('h-2 overflow-hidden rounded-full bg-slate-100', className)} role="progressbar" aria-valuenow={value} aria-valuemin={0} aria-valuemax={max}>
      <div className={cn('h-full rounded-full transition-[width] duration-500 ease-out', !color && (colorClass ?? auto))} style={{ width: `${pct}%`, background: color }} />
    </div>
  )
}
