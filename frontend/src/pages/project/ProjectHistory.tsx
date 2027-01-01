import { AuditEntries } from '../../components/AuditEntries'
import { useProject } from '../../work/project'

export function ProjectHistory() {
  const { projectId } = useProject()
  return (
    <section aria-labelledby="history">
      <h2 id="history">Audit log</h2>
      <AuditEntries key={projectId} projectId={projectId} />
    </section>
  )
}
