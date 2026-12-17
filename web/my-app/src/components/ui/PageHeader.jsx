/** En-tête de page : titre, sous-titre et actions alignées à droite (côté « fin » en RTL). */
export function PageHeader({ title, subtitle, actions }) {
  return (
    <div className="mb-7 flex flex-wrap items-end justify-between gap-4">
      <div className="min-w-0">
        <h1 className="flex items-center gap-3 text-[26px] leading-tight font-bold text-ink sm:text-[28px]">
          <span className="h-7 w-1.5 shrink-0 rounded-full bg-gradient-to-b from-brand-light to-brand" aria-hidden />
          {title}
        </h1>
        {subtitle && <p className="mt-1.5 max-w-2xl ps-[18px] text-[14px] text-slate-500">{subtitle}</p>}
      </div>
      {actions && <div className="flex flex-wrap items-center gap-2.5">{actions}</div>}
    </div>
  )
}
