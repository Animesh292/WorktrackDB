import { keyFrom } from './key'

type Workspace = { status?: string; activeAdmins?: number; city?: string; state?: string; country?: string }
type Department = { status?: string; workspaceStatus?: string; headEligible?: boolean; departmentHeadEmpId?: string; employees?: number; capacity?: number }

export const isActive = (x: { status?: string }) => x.status?.toLowerCase() === 'active'
/** People can work in it: neither the department nor its workspace is inactive. */
export const isOpen = (d: Department) => isActive(d) && isActive({ status: d.workspaceStatus })
export const isFull = (d: Department) => (d.employees ?? 0) >= (d.capacity ?? 0)

/** Why nobody can be approved for a department at the moment, or null. */
export function gapOf(d: Department): { label: string; text: string } | null {
  if (!isOpen(d)) return null
  if (!d.departmentHeadEmpId) return { label: 'No head', text: 'No head yet. Applications wait until there is one.' }
  if (!d.headEligible) return { label: 'Head not available', text: 'The head is no longer an active Admin here. Applications wait until there is a new one.' }
  if (isFull(d)) return { label: 'Full', text: 'Every place is taken. Applications wait until there is room.' }
  return null
}

export const placeOf = (w: Workspace) => [w.city, w.state, w.country].filter(Boolean).join(', ')

/** A code of at most five letters or digits that is still free, made from the name. */
export function codeFrom(name: string, taken: string[]): string {
  const base = keyFrom(name).slice(0, 5)
  if (!base || !taken.includes(base)) return base
  for (let n = 2; n < 100; n++) {
    const code = base.slice(0, 5 - String(n).length) + n
    if (!taken.includes(code)) return code
  }
  return ''
}

export type SetupStep = 'department' | 'admin'

/** What a workspace still needs before people can be approved. Empty when it is ready, or not in use. */
export function missingIn(w: Workspace, departments: Department[]): SetupStep[] {
  if (!isActive(w)) return []
  const open = departments.filter(isActive)
  return [...(open.length ? [] : ['department' as const]), ...(w.activeAdmins ? [] : ['admin' as const])]
}
