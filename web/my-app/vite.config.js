import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'
import { defineConfig } from 'vite'
import { fileURLToPath, URL } from 'node:url'

// Configuration Vite : React + Tailwind CSS v4 (plugin officiel) et alias "@" vers src/.
export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: {
    alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) },
  },
  server: { port: 5173 },
  // Le bundle principal contient les traductions fr/ar/en : limite d'avertissement relevée.
  build: { chunkSizeWarningLimit: 700 },
})
