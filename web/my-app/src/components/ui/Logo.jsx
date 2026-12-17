import { cn } from '@/lib/cn'

/** Logo LogiSphere : planète orange + anneau, « Logi » + « Sphere » en orange. */
export function Logo({ className, light = true }) {
  return (
    <span className={cn('inline-flex items-center gap-2.5 font-display [font-feature-settings:normal] text-[21px] font-extrabold tracking-[-0.03em]', className)} dir="ltr">
      <svg viewBox="0 0 32 32" className="size-8" aria-hidden>
        <circle cx="16" cy="16" r="9.5" fill="#F26B1D" />
        <ellipse cx="16" cy="16" rx="15" ry="5.5" fill="none" stroke={light ? '#fff' : '#0B1F3A'} strokeWidth="2.2" transform="rotate(-20 16 16)" />
      </svg>
      <span className={light ? 'text-white' : 'text-navy'}>
        Logi<span className="text-brand">Sphere</span>
      </span>
    </span>
  )
}
