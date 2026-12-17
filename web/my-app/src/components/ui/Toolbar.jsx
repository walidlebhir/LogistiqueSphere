import { Search } from 'lucide-react'
import { cn } from '@/lib/cn'

/** Onglets de filtre (« Toutes / Collectes / Livraisons »…). */
export function FilterTabs({ options, value, onChange, className }) {
  return (
    <div role="tablist" className={cn('inline-flex flex-wrap gap-1 rounded-xl bg-slate-100/80 p-1', className)}>
      {options.map((o) => (
        <button
          key={o.value}
          type="button"
          role="tab"
          aria-selected={value === o.value}
          onClick={() => onChange(o.value)}
          className={cn(
            'rounded-lg px-3 py-1.5 text-[12.5px] font-semibold transition-all',
            value === o.value ? 'bg-white text-navy shadow-[0_1px_3px_rgba(11,31,58,.12)]' : 'text-slate-500 hover:text-ink',
          )}
        >
          {o.label}
        </button>
      ))}
    </div>
  )
}

/** Champ de recherche compact. */
export function SearchInput({ value, onChange, placeholder, className }) {
  return (
    <label className={cn('flex items-center gap-2 rounded-[10px] border border-line bg-white px-3 py-2 text-slate-400 transition-[border-color,box-shadow] hover:border-slate-300 focus-within:border-brand focus-within:ring-4 focus-within:ring-brand/15', className)}>
      <Search className="size-4 shrink-0" aria-hidden />
      <span className="sr-only">{placeholder}</span>
      <input
        type="search"
        value={value}
        onChange={(e) => onChange(e.target.value)}
        placeholder={placeholder}
        className="w-full bg-transparent text-[13px] text-ink outline-none placeholder:text-slate-400"
      />
    </label>
  )
}
