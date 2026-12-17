import { create } from 'zustand'
import { persist } from 'zustand/middleware'

/**
 * État d'interface non sensible (persisté en localStorage : aucune donnée personnelle ni jeton).
 */
export const useUiStore = create(
  persist(
    (set) => ({
      language: 'fr',
      sidebarOpen: false, // tiroir de navigation sur mobile
      setLanguage: (language) => set({ language }),
      toggleSidebar: () => set((s) => ({ sidebarOpen: !s.sidebarOpen })),
      closeSidebar: () => set({ sidebarOpen: false }),
    }),
    { name: 'ls.ui', partialize: (s) => ({ language: s.language }) },
  ),
)
