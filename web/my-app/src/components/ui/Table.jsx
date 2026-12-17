import { cn } from '@/lib/cn'

/** Tableau responsive (défilement horizontal sur mobile), en-têtes alignés sur le début de ligne. */
export function Table({ columns, children, minWidth = 720 }) {
  return (
    <div className="-mx-5 overflow-x-auto px-5">
      <table className="w-full text-[13.5px]" style={{ minWidth }}>
        <thead>
          <tr className="bg-slate-50/80 text-[11px] uppercase text-slate-500 [&>th:first-child]:rounded-s-lg [&>th:last-child]:rounded-e-lg">
            {columns.map((c, i) => (
              <th key={i} scope="col" className={cn('px-3 py-2.5 font-semibold', c.end ? 'text-end' : 'text-start')}>
                {c.label}
              </th>
            ))}
          </tr>
        </thead>
        <tbody className="[&>tr]:border-b [&>tr]:border-[#F1F4F8] [&>tr]:transition-colors [&>tr:hover]:bg-slate-50/70 [&>tr:last-child]:border-0 [&_td]:px-3 [&_td]:py-3.5">
          {children}
        </tbody>
      </table>
    </div>
  )
}
