import i18n from 'i18next'
import { initReactI18next } from 'react-i18next'
import fr from './locales/fr.json'
import en from './locales/en.json'
import ar from './locales/ar.json'

/**
 * Internationalisation (RG-TR-06) : français par défaut, arabe (RTL) et anglais.
 * Langue initiale : préférence enregistrée > navigateur > fr.
 */
export const LANGUAGES = [
  { code: 'fr', label: 'FR', name: 'Français' },
  { code: 'ar', label: 'العربية', name: 'العربية' },
  { code: 'en', label: 'EN', name: 'English' },
]

function initialLanguage() {
  try {
    const saved = JSON.parse(localStorage.getItem('ls.ui') ?? '{}')?.state?.language
    if (saved) return saved
  } catch {
    /* préférence illisible : on ignore */
  }
  const nav = navigator.language?.slice(0, 2)
  return LANGUAGES.some((l) => l.code === nav) ? nav : 'fr'
}

/** Met à jour <html lang dir> à chaque changement de langue (mise en page RTL). */
function applyDocumentDirection(lng) {
  document.documentElement.lang = lng
  document.documentElement.dir = lng === 'ar' ? 'rtl' : 'ltr'
}

i18n.use(initReactI18next).init({
  resources: { fr: { translation: fr }, en: { translation: en }, ar: { translation: ar } },
  lng: initialLanguage(),
  fallbackLng: 'fr',
  interpolation: { escapeValue: false }, // React échappe déjà
  returnNull: false,
})

applyDocumentDirection(i18n.language)
i18n.on('languageChanged', applyDocumentDirection)

export default i18n
