import { AuditEntries } from '../../components/AuditEntries'
import { Intro } from '../../components/ui'
import { useProject } from '../../work/project'

export function ProjectHistory() {
  const { projectId } = useProject()
  return (
    <section aria-labelledby="history">
      <h2 id="history">Audit log</h2>
      <Intro>Who changed what, and when. Administrators can undo many changes for 24 hours.</Intro>
      <AuditEntries key={projectId} projectId={projectId} />
    </section>
  )
}
