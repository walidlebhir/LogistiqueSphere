import { useId } from 'react'

/**
 * Courbe en aires SVG sans dépendance (réservations par jour).
 * Reste en LTR même en arabe : l'axe du temps se lit de gauche à droite.
 * @param {{series: {values:number[], color:string, dashed?:boolean, fill?:boolean}[], labels?: string[], height?: number}} props
 */
export function AreaChart({ series, labels = [], height = 230, ariaLabel }) {
  const gradientId = useId()
  const W = 640
  const H = height
  const pad = { l: 34, r: 8, t: 12, b: 24 }
  const all = series.flatMap((s) => s.values)
  const max = Math.ceil(Math.max(...all) / 10) * 10 + 10
  const n = series[0]?.values.length ?? 0
  const x = (i) => pad.l + (i * (W - pad.l - pad.r)) / Math.max(1, n - 1)
  const y = (v) => pad.t + (1 - v / max) * (H - pad.t - pad.b)

  // Courbe lissée (Catmull-Rom → Bézier)
  const path = (vals) =>
    vals
      .map((v, i) => {
        if (i === 0) return `M${x(0)},${y(v)}`
        const p0 = vals[Math.max(0, i - 2)], p1 = vals[i - 1], p2 = v, p3 = vals[Math.min(n - 1, i + 1)]
        const c1x = x(i - 1) + (x(i) - x(Math.max(0, i - 2))) / 6
        const c1y = y(p1) + (y(p2) - y(p0)) / 6
        const c2x = x(i) - (x(Math.min(n - 1, i + 1)) - x(i - 1)) / 6
        const c2y = y(p2) - (y(p3) - y(p1)) / 6
        return `C${c1x},${c1y} ${c2x},${c2y} ${x(i)},${y(p2)}`
      })
      .join(' ')

  const ticks = [0, 0.25, 0.5, 0.75, 1].map((f) => Math.round(max * f))
  const last = series[0]?.values.length - 1

  return (
    <svg viewBox={`0 0 ${W} ${H}`} className="h-auto w-full" role="img" aria-label={ariaLabel} dir="ltr">
      <defs>
        <linearGradient id={gradientId} x1="0" x2="0" y1="0" y2="1">
          <stop offset="0%" stopColor="#F26B1D" stopOpacity=".22" />
          <stop offset="100%" stopColor="#F26B1D" stopOpacity="0" />
        </linearGradient>
      </defs>
      {ticks.map((tk) => (
        <g key={tk}>
          <line x1={pad.l} x2={W - pad.r} y1={y(tk)} y2={y(tk)} stroke="#EEF1F6" />
          <text x={pad.l - 8} y={y(tk) + 4} fontSize="10.5" fill="#94A3B8" textAnchor="end">{tk}</text>
        </g>
      ))}
      {labels.map((lab, i) =>
        lab ? (
          <text key={i} x={x(i)} y={H - 6} fontSize="10.5" fill="#94A3B8" textAnchor="middle">{lab}</text>
        ) : null,
      )}
      {series.map((s, si) => (
        <g key={si}>
          {s.fill && <path d={`${path(s.values)} L${x(n - 1)},${y(0)} L${x(0)},${y(0)} Z`} fill={`url(#${gradientId})`} />}
          <path d={path(s.values)} fill="none" stroke={s.color} strokeWidth="2.4" strokeDasharray={s.dashed ? '6 5' : undefined} strokeLinecap="round" />
        </g>
      ))}
      {series[0] && (
        <g>
          <line x1={x(last)} x2={x(last)} y1={pad.t} y2={y(0)} stroke="#F26B1D" strokeDasharray="3 4" opacity=".5" />
          <circle cx={x(last)} cy={y(series[0].values[last])} r="5" fill="#fff" stroke="#F26B1D" strokeWidth="2.5" />
          <rect x={x(last) - 40} y={y(series[0].values[last]) - 34} width="36" height="22" rx="6" fill="#0B1F3A" />
          <text x={x(last) - 22} y={y(series[0].values[last]) - 19} fontSize="12" fontWeight="700" fill="#fff" textAnchor="middle">
            {series[0].values[last]}
          </text>
        </g>
      )}
    </svg>
  )
}
