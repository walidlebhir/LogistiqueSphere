import { QueryClientProvider } from '@tanstack/react-query'
import { RouterProvider } from 'react-router'
import { queryClient } from '@/api/queryClient'
import { Toaster } from '@/components/ui/Toaster'
import { router } from '@/routes/router'

/** Racine de l'application : cache serveur (TanStack Query), routeur, notifications. */
export default function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <RouterProvider router={router} />
      <Toaster />
    </QueryClientProvider>
  )
}
