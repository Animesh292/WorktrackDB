import { Link, NavLink, Outlet, useParams } from 'react-router'
import { Hero } from '../../components/Hero'
import { Track } from '../../components/Track'
import { ErrorNote } from '../../components/ui'
import { useProjectQueries, type ProjectContext } from '../../work/project'
import { workLine } from '../../work/status'
import { Status } from '../Projects'

export function ProjectLayout() {
  const projectId = Number(useParams().projectId)
  const { project, permissions, metrics } = useProjectQueries(projectId)
  if (!Number.isInteger(projectId) || projectId <= 0) return <Hero place={<Link to="/projects">Projects</Link>} title="Project not found" />
  const error = project.error ?? permissions.error
  if (error || !project.data || !permissions.data) {
    const retry = () => void Promise.all([project.refetch(), permissions.refetch()])
    return <Hero place={<Link to="/projects">Projects</Link>} title={error ? 'This project cannot be shown' : 'Loading the project…'}><ErrorNote error={error} onRetry={retry} /></Hero>
  }

  const granted = permissions.data
  const context: ProjectContext = {
    projectId,
    project: project.data,
    permissions: granted,
    can: (permission) => !granted.readOnly && (granted.permissions?.includes(permission) ?? false),
  }
  return (
    <>
      <Hero place={<><Link to="/projects">Projects</Link>, {project.data.projectKey}, {project.data.workspaceName}</>} title={project.data.name ?? ''}>
        <p className="hero-status"><Status status={project.data.status} />{granted.readOnly && ' This project is closed and can only be read.'}</p>
        {metrics.data && <Track label="Work items of this project by status" {...workLine(metrics.data.itemsByStatus)} />}
      </Hero>
      <nav className="tabs" aria-label="Project">
        <div className="wide">
          <NavLink to="." end>Overview</NavLink>
          <NavLink to="members">Members</NavLink>
        </div>
      </nav>
      <div className="wide page"><Outlet context={context} /></div>
    </>
  )
}
