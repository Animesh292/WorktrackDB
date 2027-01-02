import { AuditEntries } from '../../components/AuditEntries'
import { Intro } from '../../components/ui'
import { useProject } from '../../work/project'

export function ProjectHistory() {
  const { projectId } = useProject()
  return (
    <section aria-labelledby="history">
      <h2 id="history">Audit log</h2>
      <Intro>Every recorded change in this project: who did what, and when. An administrator can roll back many of them within 24 hours.</Intro>
      <AuditEntries key={projectId} projectId={projectId} />
    </section>
  )
}
