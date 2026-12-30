import { useState } from 'react'
import { Link } from 'react-router'
import { useTranslation } from 'react-i18next'
import { ArrowRight, Clock, Mail, MapPin, Menu, X } from 'lucide-react'
import { Logo } from '@/components/ui/Logo'
import { Button } from '@/components/ui/Button'
import { LanguageSwitcher } from '@/components/ui/LanguageSwitcher'
import { cn } from '@/lib/cn'

const LINKS = [
  { href: '#top', key: 'home' },
  { href: '#features', key: 'features' },
  { href: '#pro', key: 'pro' },
  { href: '#pricing', key: 'pricing' },
  { href: '/marketplace/tracking', key: 'track' },
  { href: '#contact', key: 'contact' },
]

/** Bandeau d'informations + barre de navigation du site vitrine. */
export function LandingHeader() {
  const { t } = useTranslation()
  const [open, setOpen] = useState(false)
  return (
    <header className="relative z-30 bg-navy text-slate-300">
      <div className="border-b border-white/10">
        <div className="mx-auto flex max-w-7xl items-center gap-6 px-5 py-2 text-xs">
          <span className="hidden items-center gap-1.5 sm:flex"><MapPin className="size-3.5 text-brand" aria-hidden />{t('landing.topbar.city')}</span>
          <span className="hidden items-center gap-1.5 md:flex" dir="ltr"><Mail className="size-3.5 text-brand" aria-hidden />contact@logisphere.ma</span>
          <span className="hidden items-center gap-1.5 md:flex"><Clock className="size-3.5 text-brand" aria-hidden />{t('landing.topbar.hours')}</span>
          <LanguageSwitcher dark className="ms-auto" />
        </div>
      </div>
      <nav className="mx-auto flex max-w-7xl items-center gap-6 px-5 py-4 xl:gap-8" aria-label="Site">
        <Link to="/" aria-label="LogiSphere" className="shrink-0"><Logo /></Link>
        <ul className="hidden min-w-0 flex-1 items-center gap-5 whitespace-nowrap text-[13.5px] font-medium xl:flex 2xl:gap-7">
          {LINKS.map((l, i) => (
            <li key={l.key}>
              <a href={l.href} className={cn('relative pb-1 transition-colors after:absolute after:inset-x-0 after:-bottom-0.5 after:h-0.5 after:origin-center after:scale-x-0 after:rounded-full after:bg-brand after:transition-transform hover:text-white hover:after:scale-x-100', i === 0 && 'text-white after:scale-x-100')}>{t(`landing.menu.${l.key}`)}</a>
            </li>
          ))}
        </ul>
        <div className="ms-auto hidden shrink-0 items-center gap-5 whitespace-nowrap xl:flex">
          <Link to="/marketplace" className="text-[13.5px] font-semibold text-white transition-colors hover:text-brand">{t('catalog.nav')}</Link>
          <Link to="/login" className="text-[13.5px] font-semibold text-white transition-colors hover:text-brand">{t('landing.menu.login')}</Link>
          <a href="#contact"><Button>{t('landing.menu.demo')}<ArrowRight className="size-4 rtl:rotate-180" aria-hidden /></Button></a>
        </div>
        <button type="button" className="ms-auto rounded-lg p-1.5 text-white transition-colors hover:bg-white/10 xl:hidden" onClick={() => setOpen(!open)} aria-expanded={open} aria-label={t('common.openMenu')}>
          {open ? <X className="size-6" /> : <Menu className="size-6" />}
        </button>
      </nav>
      {open && (
        <ul className="animate-fade-up space-y-1 border-t border-white/10 px-5 py-4 xl:hidden">
          {LINKS.map((l) => (
            <li key={l.key}><a href={l.href} onClick={() => setOpen(false)} className="block rounded-lg px-3 py-2 hover:bg-white/5">{t(`landing.menu.${l.key}`)}</a></li>
          ))}
          <li><Link to="/marketplace" className="block rounded-lg px-3 py-2 font-semibold text-white hover:bg-white/5">{t('catalog.nav')}</Link></li>
          <li className="pt-2"><Link to="/login"><Button className="w-full">{t('landing.menu.login')}</Button></Link></li>
        </ul>
      )}
    </header>
  )
}
