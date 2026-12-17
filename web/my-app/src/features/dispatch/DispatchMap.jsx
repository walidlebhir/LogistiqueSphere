import { useTranslation } from 'react-i18next'
import { Building2 } from 'lucide-react'
import { initials } from '@/lib/format'

/**
 * Carte stylisée des missions en cours (maquette 04). Illustration statique en attendant le flux GPS
 * temps réel (US-DSP-06) et une librairie cartographique (MapLibre / Leaflet).
 */
const ROUTES = [
  { color: '#2563EB', d: 'M265 230 C 340 190, 420 160, 520 80', at: [480, 160] },
  { color: '#F26B1D', d: 'M265 230 C 230 290, 170 330, 120 400', at: [120, 375] },
  { color: '#16A34A', d: 'M265 230 C 380 260, 470 300, 620 360', at: [555, 320] },
  { color: '#7C3AED', d: 'M265 230 C 300 160, 340 110, 400 60', at: [375, 85] },
]

export function DispatchMap({ routes = [], hubName }) {
  const { t } = useTranslation()
  return (
    <div className="relative overflow-hidden rounded-xl bg-[#E8EEF6]" dir="ltr">
      <svg viewBox="0 0 680 440" className="h-auto w-full" role="img" aria-label={t('dispatch.map')}>
        <path d="M0 0 H150 Q120 40 0 60 Z" fill="#BFD7F5" />
        {[60, 150, 250, 340].map((y) => <path key={y} d={`M0 ${y} Q340 ${y + 30} 680 ${y - 10}`} stroke="#fff" strokeWidth="9" fill="none" />)}
        {[110, 260, 420, 560].map((x) => <path key={x} d={`M${x} 0 Q${x + 30} 220 ${x - 20} 440`} stroke="#fff" strokeWidth="7" fill="none" />)}
        <rect x="280" y="250" width="70" height="70" rx="6" fill="#CDE7D0" />
        {ROUTES.map((r, i) => (
          <g key={i}>
            <path d={r.d} stroke={r.color} strokeWidth="3.5" fill="none" strokeLinecap="round" />
            {routes[i] && (
              <g transform={`translate(${r.at[0]} ${r.at[1]})`}>
                <circle r="15" fill={r.color} stroke="#fff" strokeWidth="3" />
                <text y="4" textAnchor="middle" fontSize="10" fontWeight="800" fill="#fff">{initials(routes[i].driverName)}</text>
              </g>
            )}
          </g>
        ))}
      </svg>
      <div className="absolute start-[36%] top-[48%] flex items-center gap-2">
        <span className="grid size-9 place-items-center rounded-lg bg-navy text-white shadow-lg"><Building2 className="size-4" aria-hidden /></span>
        <span className="rounded-md bg-white px-2 py-1 text-[11px] font-semibold shadow">{hubName ?? 'Hub'}</span>
      </div>
      {routes.length > 0 && (
      <ul className="absolute inset-x-3 bottom-3 flex flex-wrap gap-x-4 gap-y-1 rounded-lg bg-white/95 px-3 py-2 text-[12px] text-slate-600 shadow">
        {routes.slice(0, ROUTES.length).map((r, i) => (
          <li key={r.id} className="flex items-center gap-1.5">
            <span className="size-2.5 rounded-sm" style={{ background: ROUTES[i].color }} aria-hidden /><bdi>{r.label}</bdi>
          </li>
        ))}
      </ul>
      )}
    </div>
  )
}
