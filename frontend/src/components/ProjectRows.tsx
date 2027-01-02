import { Link } from 'react-router'
import { dueText, HEALTH, percent, reason, type ProjectRow } from '../work/health'
import { personName } from '../work/names'
import { PROJECT_STATUS, ROLE_LABEL } from '../work/project'
import { shortDate } from '../work/dates'
import { Avatar, ProjectMark } from './Person'

/** One line per project: how it is doing, who leads it, how much is done and when it is due. */
export function ProjectRows({ projects, label, withRole = false }: { projects: ProjectRow[]; label: string; withRole?: boolean }) {
  return (
    <ul className="project-rows" aria-label={label}>
      {projects.map((p) => {
        const total = p.totalItems ?? 0
        const done = p.completedItems ?? 0
        const lead = personName({ empId: p.leadEmpId, firstName: p.leadFirstName, lastName: p.leadLastName })
        return (
          <li key={p.projectId}>
            <div className="project-name">
              <ProjectMark projectKey={p.projectKey} />
              <div>
                <Link to={`/projects/${p.projectId}`}>{p.name}</Link>
                <span>{[p.projectKey, p.deptName, withRole && p.myRole && `You: ${ROLE_LABEL[p.myRole]}`].filter(Boolean).join(', ')}</span>
              </div>
            </div>
            <div className="project-lead">
              <Avatar name={lead} />
              <div>
                <strong>{lead ? <><span className="sr-only">Lead: </span>{lead}</> : 'No lead'}</strong>
                <span>{p.members === 1 ? '1 person' : `${p.members ?? 0} people`}</span>
              </div>
            </div>
            <div className="project-progress">
              <strong>{total ? `${done} of ${total} done` : 'No work yet'}</strong>
              <span className="bar" aria-hidden="true"><i style={{ width: `${percent(done, total)}%` }} /></span>
              <span>{total ? `${percent(done, total)}%, ${total - done} left` : 'Add the first work item'}</span>
            </div>
            <div>
              <Mark project={p} />
              <span>{reason(p) || (p.targetEndDate ? `Due ${shortDate(p.targetEndDate)}` : dueText(p))}</span>
            </div>
          </li>
        )
      })}
    </ul>
  )
}

/** Health for a running project, otherwise its status. */
function Mark({ project }: { project: ProjectRow }) {
  if (project.health) {
    const health = HEALTH[project.health]
    return <strong className="mark-line"><i className="health-dot" style={{ background: health.color }} title={health.meaning} />{health.label}</strong>
  }
  const status = project.status && PROJECT_STATUS[project.status]
  return <strong className="mark-line">{status && <i className={`health-dot tone-${status.tone} toned`} />}{project.status === 'ACTIVE' ? 'Department inactive' : status?.label}</strong>
}
