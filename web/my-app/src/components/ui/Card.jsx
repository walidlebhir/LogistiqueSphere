import { cn } from '@/lib/cn'

/** Carte blanche arrondie avec en-tête optionnel (titre + action à droite). */
export function Card({ title, action, className, bodyClassName, children }) {
  return (
    <section className={cn('card', className)}>
      {(title || action) && (
        <header className="mb-4 flex items-center justify-between gap-3">
          {title && <h2 className="flex items-center gap-2 text-[15px] font-semibold text-ink [&>svg]:text-brand">{title}</h2>}
          {action}
        </header>
      )}
      <div className={bodyClassName}>{children}</div>
    </section>
  )
}
