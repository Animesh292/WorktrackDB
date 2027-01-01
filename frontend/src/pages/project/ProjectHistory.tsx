import { api, data } from '../../api/client'
import { ActivityList } from '../../components/ActivityList'
import { useProject } from '../../work/project'

export function ProjectHistory() {
  const { projectId } = useProject()
  return (
    <section aria-labelledby="history">
      <h2 id="history">History</h2>
      <ActivityList projectId={projectId} queryKey={['project', projectId, 'activity']} load={(page) => data(api.GET('/projects/{projectId}/activity', { params: { path: { projectId }, query: { page, size: 20 } } }))} />
    </section>
  )
}
