import { CircleCheck, CircleX, Info, X } from 'lucide-react'
import { useToastStore } from '@/stores/toastStore'
import { cn } from '@/lib/cn'

/** Pile de notifications éphémères (aria-live poli). */
export function Toaster() {
  const { toasts, dismiss } = useToastStore()
  const icons = { success: CircleCheck, error: CircleX, info: Info }
  return (
    <div aria-live="polite" className="pointer-events-none fixed inset-x-0 bottom-4 z-50 flex flex-col items-center gap-2 px-4">
      {toasts.map((toast) => {
        const Icon = icons[toast.type]
        return (
          <div key={toast.id} className={cn('pointer-events-auto flex w-full max-w-md animate-slide-up items-start gap-3 rounded-xl border-s-4 bg-navy px-4 py-3 text-white shadow-float ring-1 ring-white/10', toast.type === 'error' ? 'border-red-500' : toast.type === 'success' ? 'border-emerald-500' : 'border-brand')}>
            <Icon className={cn('mt-0.5 size-5 shrink-0', toast.type === 'error' ? 'text-red-400' : toast.type === 'success' ? 'text-emerald-400' : 'text-brand-light')} aria-hidden />
            <div className="flex-1">
              <p className="font-medium">{toast.message}</p>
              {toast.hint && <p className="mt-0.5 text-xs text-slate-400">{toast.hint}</p>}
            </div>
            <button type="button" onClick={() => dismiss(toast.id)} className="text-slate-400 hover:text-white">
              <X className="size-4" />
            </button>
          </div>
        )
      })}
    </div>
  )
}
