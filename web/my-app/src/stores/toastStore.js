import { create } from 'zustand'

/** Notifications éphémères (succès / erreur) affichées en bas d'écran. */
export const useToastStore = create((set, get) => ({
  toasts: [],
  /** @param {{type?:'success'|'error'|'info', message:string, hint?:string}} t */
  push: (t) => {
    const id = crypto.randomUUID()
    set({ toasts: [...get().toasts, { type: 'info', ...t, id }] })
    setTimeout(() => get().dismiss(id), 5000)
  },
  dismiss: (id) => set({ toasts: get().toasts.filter((t) => t.id !== id) }),
}))

export const toast = {
  success: (message) => useToastStore.getState().push({ type: 'success', message }),
  error: (message, hint) => useToastStore.getState().push({ type: 'error', message, hint }),
}
