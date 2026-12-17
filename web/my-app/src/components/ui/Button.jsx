import { cn } from '@/lib/cn'

/**
 * Bouton de la charte LogiSphere.
 * @param {'primary'|'dark'|'outline'|'ghost'|'danger'} variant
 * @param {'sm'|'md'|'lg'} size
 */
const VARIANTS = {
  primary:
    'border-transparent bg-gradient-to-b from-brand-light to-brand text-white shadow-brand hover:from-brand hover:to-brand-dark hover:shadow-[0_10px_24px_-8px_rgba(242,107,29,.75)]',
  dark: 'border-transparent bg-navy text-white shadow-[0_6px_16px_-8px_rgba(11,31,58,.6)] hover:bg-navy-3',
  outline: 'bg-white text-ink border-line shadow-[0_1px_2px_rgba(11,31,58,.05)] hover:border-slate-300 hover:bg-slate-50',
  ghost: 'border-transparent bg-transparent text-slate-600 hover:bg-slate-100 hover:text-ink',
  danger: 'border-transparent bg-red-600 text-white shadow-[0_6px_16px_-8px_rgba(220,38,38,.6)] hover:bg-red-700',
}
const SIZES = {
  sm: 'px-3 py-1.5 text-[12.5px] rounded-lg gap-1.5',
  md: 'px-4 py-2.5 text-[13.5px] rounded-[10px] gap-2',
  lg: 'px-6 py-3.5 text-[15px] rounded-xl gap-2.5',
}

export function Button({ variant = 'primary', size = 'md', loading = false, className, children, disabled, type = 'button', ...props }) {
  return (
    <button
      type={type}
      disabled={disabled || loading}
      aria-busy={loading || undefined}
      className={cn(
        'inline-flex items-center justify-center whitespace-nowrap border font-semibold transition-all duration-150 active:scale-[.97] disabled:cursor-not-allowed disabled:opacity-60 disabled:shadow-none disabled:active:scale-100',
        VARIANTS[variant],
        SIZES[size],
        className,
      )}
      {...props}
    >
      {loading && <span className="size-3.5 animate-spin rounded-full border-2 border-current border-t-transparent" aria-hidden />}
      {children}
    </button>
  )
}
