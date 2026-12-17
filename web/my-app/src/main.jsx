import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import '@/i18n' // initialise la langue et la direction (ltr/rtl) avant le premier rendu
import './index.css'
import App from './App.jsx'

createRoot(document.getElementById('root')).render(
  <StrictMode>
    <App />
  </StrictMode>,
)
