import type { ReactNode, SelectHTMLAttributes } from 'react'
import { useMe } from '../auth/useMe'
import { hueOf } from '../work/hue'
import { useAssignees } from '../work/item'
import { useNames, type Names } from '../work/names'
import { loadOf } from '../work/share'
import { initials } from './AuditEntries'

/** The round mark of a person. Decoration: the name stands beside it or is given to screen readers. */
export function Avatar({ name }: { name: string }) {
  return <span className={name ? `avatar ${hueOf(name)}` : 'avatar avatar-empty'} aria-hidden="true">{name ? initials(name) : '+'}</span>
}

/** The square mark of a project, from its key. Decoration, like the mark of a person. */
export function ProjectMark({ projectKey = '', large }: { projectKey?: string; large?: boolean }) {
  return <span className={`project-mark ${hueOf(projectKey)}${large ? ' project-mark-large' : ''}`} aria-hidden="true">{projectKey.replace(/[^A-Za-z0-9]/g, '').slice(0, 2).toUpperCase() || '·'}</span>
}

/** The people who can work on items of this project. `current` is kept in the list although the person has left. */
export function PersonSelect({ projectId, current, none = 'Nobody', ...select }: { projectId: number; current?: string; none?: string } & SelectHTMLAttributes<HTMLSelectElement>) {
  const me = useMe().data
  const names = useNames(projectId)
  const people = useAssignees(projectId)
  return (
    <select {...select}>
      <option value="">{none}</option>
      {current && !people.some((p) => p.empId === current) && <option value={current}>{names.of(current)}</option>}
      {people.map((p) => <option key={p.empId} value={p.empId}>{names.of(p.empId)}{p.empId === me?.empId && ' (you)'}</option>)}
    </select>
  )
}

/** Who works on these cards, and how many have nobody. */
export function Team({ items, names, children }: { items: { id?: number; assigneeEmpId?: string }[]; names: Names; children?: ReactNode }) {
  const load = loadOf(items)
  const nobody = load.find((l) => !l.empId)?.cards ?? 0
  return (
    <div className="team">
      {load.filter((l) => l.empId).map((l) => <span key={l.empId} className="person"><Avatar name={names.of(l.empId)} />{names.of(l.empId)}<b>{l.cards}<span className="sr-only"> {l.cards === 1 ? 'card' : 'cards'}</span></b></span>)}
      {nobody > 0 && <span className="person person-nobody">{nobody} unassigned</span>}
      {children}
    </div>
  )
}
