import { useSearchParams } from 'react-router'
import { useMe } from '../auth/useMe'
import { AuditEntries } from '../components/AuditEntries'
import { NOT_POSSIBLE } from '../work/rollback'
import { useDepartments } from './people/useDepartments'

export function AuditLog() {
  const staff = useMe().data?.role === 'Staff'
  const { places } = useDepartments()
  const department = useSearchParams()[0].get('department') ?? ''
  return (
    <div className="wide page">
      <title>Audit log, WorkTrack</title>
      <div className="title-row"><h1>Audit log</h1></div>
      <p className="lead">{staff ? 'Who changed what in the projects you can open, newest first. All times are Indian time.'
        : 'Who changed what, when and from where, newest first. All times are Indian time. An action can be rolled back for 24 hours, then it is locked.'}</p>
      {!staff && (
        <details className="chart-table explain">
          <summary>What cannot be rolled back, and why?</summary>
          <dl className="meanings">{NOT_POSSIBLE.map(([what, why]) => <div key={what}><dt>{what}</dt><dd>{why}</dd></div>)}</dl>
        </details>
      )}
      <AuditEntries key={department} places={places} department={department} />
    </div>
  )
}
