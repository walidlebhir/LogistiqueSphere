import { useParams } from 'react-router'
import { useAuthStore } from '@/stores/authStore'
import { can } from './permissions'

/**
 * Contexte du tenant courant (identifiant pris dans l'URL, RG-TR-02) :
 * appartenance, rôle et fonction `can(permission)` pour adapter l'interface.
 */
export function useTenant() {
  const { tenantId } = useParams()
  const membership = useAuthStore((s) => s.memberships.find((m) => m.tenantId === tenantId))
  const role = membership?.role
  return { tenantId, membership, role, can: (permission) => can(role, permission) }
}
