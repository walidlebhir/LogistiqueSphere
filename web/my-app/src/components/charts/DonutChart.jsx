/**
 * Anneau SVG (statut des expéditions) avec total au centre.
 * @param {{segments:{value:number,color:string,label:string}[], total:number|string, caption:string}} props
 */
export function DonutChart({ segments, total, caption, size = 190 }) {
  const r = 72
  const c = 2 * Math.PI * r
  const sum = segments.reduce((a, s) => a + s.value, 0) || 1
  // Position de départ de chaque segment = somme des longueurs précédentes.
  const arcs = segments.map((s, i) => ({
    ...s,
    len: (s.value / sum) * c,
    start: segments.slice(0, i).reduce((a, p) => a + (p.value / sum) * c, 0),
  }))
  return (
    <svg viewBox="0 0 200 200" width={size} height={size} role="img" aria-label={`${total} ${caption}`} className="mx-auto">
      <g transform="rotate(-90 100 100)">
        {arcs.map((s) => (
          <circle key={s.label} cx="100" cy="100" r={r} fill="none" stroke={s.color} strokeWidth="22" strokeDasharray={`${Math.max(0, s.len - 2)} ${c}`} strokeDashoffset={-s.start} />
        ))}
      </g>
      <text x="100" y="98" textAnchor="middle" fontSize="26" fontWeight="800" fill="#0F172A">{total}</text>
      <text x="100" y="122" textAnchor="middle" fontSize="12" fill="#64748B">{caption}</text>
    </svg>
  )
}
