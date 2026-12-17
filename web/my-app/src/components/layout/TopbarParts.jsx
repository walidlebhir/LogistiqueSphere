import { Link } from 'react-router'
import { ChevronRight, Menu } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Avatar } from '@/components/ui/Avatar'
import { cn } from '@/lib/cn'

/** Bouton « menu » (tiroir de la barre latérale), visible sur mobile et tablette. */
export function MenuButton({ onClick }) {
  const { t } = useTranslation()
  return (
    <button
      type="button"
      onClick={onClick}
      className="grid size-10 shrink-0 place-items-center rounded-xl border border-line bg-white text-slate-600 shadow-[0_1px_2px_rgba(11,31,58,.05)] transition-colors hover:bg-slate-50 hover:text-ink lg:hidden"
      aria-label={t('common.openMenu')}
    >
      <Menu className="size-5" />
    </button>
  )
}

/** Fil d'Ariane : espace courant › page courante (avec son icône). */
export function Breadcrumb({ root, page }) {
  return (
    <nav aria-label="Breadcrumb" className="hidden min-w-0 items-center gap-2 text-[13px] md:flex">
      {page?.icon && (
        <span className="grid size-9 shrink-0 place-items-center rounded-xl bg-gradient-to-br from-orange-50 to-brand-soft text-brand ring-1 ring-inset ring-orange-200/70">
          <page.icon className="size-[18px]" aria-hidden />
        </span>
      )}
      <div className="min-w-0 leading-tight">
        <p className="truncate text-[11.5px] font-medium text-slate-400">{root}</p>
        <p className="flex items-center gap-1 truncate font-bold text-ink">
          <ChevronRight className="size-3.5 shrink-0 text-slate-300 rtl:rotate-180" aria-hidden />
          <span className="truncate">{page?.label}</span>
        </p>
      </div>
    </nav>
  )
}

/** Pastille utilisateur : avatar, prénom et rôle. Lien si `to` est fourni. */
export function UserChip({ user, role, to, title }) {
  const content = (
    <>
      <span className="relative">
        <Avatar name={user.fullName} size="sm" className="ring-2 ring-white" />
        <span className="absolute -bottom-0.5 -end-0.5 size-2.5 rounded-full bg-emerald-500 ring-2 ring-white" aria-hidden />
      </span>
      <span className="hidden min-w-0 text-start leading-tight sm:block">
        <span className="block max-w-36 truncate text-[13px] font-semibold text-ink">{user.firstName ?? user.email}</span>
        {role && <span className="block max-w-36 truncate text-[11px] text-slate-500">{role}</span>}
      </span>
    </>
  )
  const cls = 'flex items-center gap-2.5 rounded-full border border-line bg-white py-1 ps-1 pe-1 shadow-[0_1px_2px_rgba(11,31,58,.05)] sm:pe-3.5'
  return to ? (
    <Link to={to} title={title} className={cn(cls, 'transition-colors hover:border-slate-300 hover:bg-slate-50')}>{content}</Link>
  ) : (
    <span className={cls}>{content}</span>
  )
}

/** Séparateur vertical fin entre groupes d'actions. */
export const Divider = () => <span className="hidden h-7 w-px bg-line sm:block" aria-hidden />
