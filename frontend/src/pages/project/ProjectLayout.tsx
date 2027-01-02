import { Link, Outlet, useParams } from 'react-router'
import { Hero } from '../../components/Hero'
import { ProjectMark } from '../../components/Person'
import { ErrorNote } from '../../components/ui'
import { useNames } from '../../work/names'
import { readOnlyReason, useProject, useProjectQueries, type ProjectContext } from '../../work/project'
import { Status } from '../Projects'
import { ProjectTabs } from './ProjectTabs'

/** Loads the project and what the person may do in it, for every page below /projects/:projectId. */
export function ProjectGate() {
  const projectId = Number(useParams().projectId)
  const { project, permissions } = useProjectQueries(projectId)
  useNames(projectId) // loaded together with the project, so that the pages below do not show the ids first
  const place = <Link to="/projects">Projects</Link>
  if (!Number.isInteger(projectId) || projectId <= 0) return <Hero place={place} title="Project not found" />
  const error = project.error ?? permissions.error
  if (error || !project.data || !permissions.data) {
    const retry = () => void Promise.all([project.refetch(), permissions.refetch()])
    return <Hero place={place} title={error ? 'This project cannot be shown' : 'Loading the project…'}><ErrorNote error={error} onRetry={retry} /></Hero>
  }
  const granted = permissions.data
  const context: ProjectContext = {
    projectId,
    project: project.data,
    permissions: granted,
    can: (permission) => !granted.readOnly && (granted.permissions?.includes(permission) ?? false),
  }
  return <div className="project-area"><Outlet context={context} /></div>
}

export function ProjectLayout() {
  const context = useProject()
  const { project, permissions } = context
  return (
    <>
      <Hero compact mark={<ProjectMark large projectKey={project.projectKey} />} place={<><Link to="/projects">Projects</Link>, {project.projectKey}, {project.workspaceName}</>} title={project.name ?? ''}>
        <p className="hero-status"><Status status={project.status} /> {readOnlyReason(project, permissions)}</p>
      </Hero>
      <ProjectTabs />
      <div className="wide page"><Outlet context={context} /></div>
    </>
  )
}
