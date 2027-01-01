import { useSearchParams } from 'react-router'
import { AuditEntries } from '../components/AuditEntries'
import { useDepartments } from './people/useDepartments'

export function AuditLog() {
  const { places } = useDepartments()
  const department = useSearchParams()[0].get('department') ?? ''
  return (
    <div className="wide page">
      <title>Audit log, WorkTrack</title>
      <div className="title-row"><h1>Audit log</h1></div>
      <p className="lead">Who changed what in the projects you can open, newest first.</p>
      <AuditEntries key={department} places={places} department={department} />
    </div>
  )
}
