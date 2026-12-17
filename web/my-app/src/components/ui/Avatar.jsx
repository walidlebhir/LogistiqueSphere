import { initials } from '@/lib/format'
import { cn } from '@/lib/cn'

/** Avatar à initiales ; la couleur est stable pour un même nom. */
const COLORS = ['bg-blue-600', 'bg-brand', 'bg-green-600', 'bg-amber-600', 'bg-red-600', 'bg-violet-600', 'bg-cyan-600', 'bg-pink-600']

export function Avatar({ name, size = 'md', className }) {
  const index = [...(name ?? '')].reduce((a, c) => a + c.charCodeAt(0), 0) % COLORS.length
  return (
    <span
      aria-hidden
      className={cn(
        'grid shrink-0 place-items-center rounded-full font-bold text-white',
        size === 'sm' ? 'size-7 text-[11px]' : 'size-9 text-[13px]',
        COLORS[index],
        className,
      )}
    >
      {initials(name)}
    </span>
  )
}
