import { useEffect, useId, useRef } from 'react'
import { X } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { cn } from '@/lib/cn'

/**
 * Fenêtre accessible basée sur <dialog> natif (focus piégé, Échap pour fermer).
 *
 * - `variant="drawer"` (par défaut) : panneau latéral qui glisse depuis le côté « fin » de l'écran
 *   (droite en français / anglais, gauche en arabe). Utilisé pour les formulaires de création et d'édition.
 * - `variant="dialog"` : petite fenêtre centrée, réservée aux confirmations.
 *
 * `width` : largeur maximale (classe Tailwind max-w-*), conservée pour les deux variantes.
 */
/** Largeur du panneau latéral : un cran plus étroit qu'une fenêtre centrée de même `width`. */
const DRAWER_WIDTH = { 'max-w-lg': 'sm:max-w-md', 'max-w-xl': 'sm:max-w-lg', 'max-w-2xl': 'sm:max-w-xl', 'max-w-3xl': 'sm:max-w-xl', 'max-w-4xl': 'sm:max-w-2xl' }

export function Modal({ open, onClose, title, subtitle, children, footer, width = 'max-w-lg', variant = 'drawer' }) {
  const ref = useRef(null)
  const titleId = useId()
  const { t } = useTranslation()
  const drawer = variant === 'drawer'

  useEffect(() => {
    const dialog = ref.current
    if (!dialog) return
    if (open && !dialog.open) dialog.showModal()
    if (!open && dialog.open) dialog.close()
  }, [open])

  return (
    <dialog
      ref={ref}
      aria-labelledby={titleId}
      onCancel={(e) => {
        e.preventDefault()
        onClose()
      }}
      onClick={(e) => e.target === ref.current && onClose()}
      className={cn(
        'bg-white p-0 text-ink backdrop:bg-navy/55',
        drawer
          ? cn('drawer m-0 ms-auto h-dvh max-h-dvh w-full border-s border-line shadow-[-24px_0_60px_-20px_rgba(11,31,58,.35)] rtl:shadow-[24px_0_60px_-20px_rgba(11,31,58,.35)]', DRAWER_WIDTH[width] ?? width)
          : cn('m-auto w-[calc(100%-2rem)] rounded-2xl border border-line shadow-float', width),
      )}
    >
      {open && (
        <div className={cn('flex flex-col', drawer ? 'h-full' : 'max-h-[85vh]')}>
          <header className={cn('flex shrink-0 items-start justify-between gap-4 border-b border-line px-6', drawer ? 'py-5' : 'py-4')}>
            <div className="flex min-w-0 items-start gap-3">
              {drawer && <span className="mt-1 h-6 w-1 shrink-0 rounded-full bg-gradient-to-b from-brand-light to-brand" aria-hidden />}
              <div className="min-w-0">
                <h2 id={titleId} className={cn('font-bold', drawer ? 'text-[19px]' : 'text-[17px]')}>{title}</h2>
                {subtitle && <p className="mt-0.5 text-[13px] text-slate-500">{subtitle}</p>}
              </div>
            </div>
            <button
              type="button"
              onClick={onClose}
              className="grid size-9 shrink-0 place-items-center rounded-xl border border-line text-slate-500 transition-colors hover:bg-slate-100 hover:text-ink"
              aria-label={t('common.close')}
            >
              <X className="size-4" />
            </button>
          </header>
          <div className={cn('overflow-y-auto px-6', drawer ? 'flex-1 py-6' : 'py-5')}>{children}</div>
          {footer && (
            <footer className={cn('flex shrink-0 justify-end gap-2 border-t border-line bg-slate-50/80 px-6 py-4', !drawer && 'rounded-b-2xl')}>
              {footer}
            </footer>
          )}
        </div>
      )}
    </dialog>
  )
}
