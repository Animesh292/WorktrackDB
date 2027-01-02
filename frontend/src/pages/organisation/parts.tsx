import { Link } from 'react-router'
import { Avatar } from '../../components/Person'
import { percent } from '../../work/health'
import { gapOf, isActive, isFull, isOpen } from '../../work/organisation'
import { headOf, type Department } from '../people/useDepartments'

export const count = (n = 0, one: string, many = `${one}s`) => `${n} ${n === 1 ? one : many}`

export const NotSet = () => <span className="not-set">Not set</span>

export function State({ of }: { of: { status?: string } }) {
  return <span className={`status tone-${isActive(of) ? 'completed' : 'cancelled'}`}>{isActive(of) ? 'Active' : 'Inactive'}</span>
}

export function Places({ department: d }: { department: Department }) {
  return (
    <div className="places">
      <p><strong>{d.employees}</strong> of {d.capacity ?? 0} places taken</p>
      <span className={isFull(d) ? 'bar bar-full' : 'bar'} aria-hidden="true"><i style={{ width: `${Math.min(100, percent(d.employees, d.capacity))}%` }} /></span>
    </div>
  )
}

export function DepartmentCards({ departments, label, onAdd }: { departments: Department[]; label: string; onAdd?: () => void }) {
  return (
    <ul className="dept-cards" aria-label={label}>
      {departments.map((d) => <li key={d.deptId}><Card department={d} /></li>)}
      {onAdd && <li><button type="button" className="dept-add" onClick={onAdd}>+ Add a department</button></li>}
    </ul>
  )
}

function Card({ department: d }: { department: Department }) {
  const gap = gapOf(d)
  const head = headOf(d)
  const work = [[d.pendingReviews, 'in review'], [d.blockedItems, 'blocked'], [d.overdueItems, 'overdue']] as const
  return (
    <article className={isOpen(d) ? 'dept-card' : 'dept-card dept-resting'}>
      <p className="dept-top"><span>{d.deptId}</span>{!isActive(d) ? <State of={d} /> : gap && <span className="status tone-in_progress">{gap.label}</span>}</p>
      <h3><Link to={`/departments/${d.workspaceId}/${d.deptId}`}>{d.deptName ?? d.deptId}</Link></h3>
      <p className="dept-head"><Avatar name={head} /><span>{head || 'Nobody'}<small>Head</small></span></p>
      <Places department={d} />
      <p className="dept-work">
        <span>{isOpen(d) ? count(d.openProjects, 'open project') : `${count(d.restingProjects, 'project')} resting`}</span>
        {work.map(([n, name]) => Boolean(n) && <span key={name} className={name === 'in review' ? '' : 'alarm'}>{n} {name}</span>)}
      </p>
    </article>
  )
}
