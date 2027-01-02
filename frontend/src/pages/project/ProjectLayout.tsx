import { Link, NavLink, Outlet, useMatch, useParams } from 'react-router'
import { Hero } from '../../components/Hero'
import { Track } from '../../components/Track'
import { ErrorNote } from '../../components/ui'
import { useNames } from '../../work/names'
import { readOnlyReason, useProject, useProjectQueries, type ProjectContext } from '../../work/project'
import { workLine } from '../../work/status'
import { Status } from '../Projects'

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
  return <Outlet context={context} />
}

export function ProjectLayout() {
  const context = useProject()
  const { project, projectId, permissions } = context
  const metrics = useProjectQueries(projectId).metrics
  // The board shows the same numbers and needs the room
  const onWork = Boolean(useMatch('/projects/:projectId/work-items'))
  return (
    <>
      <Hero compact={onWork} place={<><Link to="/projects">Projects</Link>, {project.projectKey}, {project.workspaceName}</>} title={project.name ?? ''}>
        <p className="hero-status"><Status status={project.status} /> {readOnlyReason(project, permissions)}</p>
        {metrics.data && !onWork && <Track label="Work items of this project by status" {...workLine(metrics.data.itemsByStatus)} />}
      </Hero>
      <nav className="tabs" aria-label="Project">
        <div className="wide">
          <NavLink to="." end>Overview</NavLink>
          <NavLink to="work-items">Work</NavLink>
          <NavLink to="sprints">Sprints</NavLink>
          <NavLink to="members">Members</NavLink>
          <NavLink to="history">Audit log</NavLink>
        </div>
      </nav>
      <div className="wide page"><Outlet context={context} /></div>
    </>
  )
}
