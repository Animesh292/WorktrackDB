import { useState } from 'react'
import { Link } from 'react-router'
import { api, data } from '../../api/client'
import { Dialog, ErrorNote, Intro } from '../../components/ui'
import { longDate } from '../../work/dates'
import { useNames } from '../../work/names'
import { useChange, useProject, useProjectQueries, type ProjectStatus } from '../../work/project'
import { ProjectForm } from './ProjectForm'

type Step = { to: ProjectStatus; action: string; explanation: string }
const STEPS: Partial<Record<ProjectStatus, Step[]>> = {
  DRAFT: [
    { to: 'ACTIVE', action: 'Start project', explanation: 'The project becomes active. It cannot go back to draft.' },
    { to: 'CANCELLED', action: 'Cancel project', explanation: 'The project is closed for good and can only be read afterwards.' },
  ],
  ACTIVE: [
    { to: 'COMPLETED', action: 'Complete project', explanation: 'The project is closed for good and can only be read afterwards. An active sprint must be closed first.' },
    { to: 'CANCELLED', action: 'Cancel project', explanation: 'The project is closed for good and can only be read afterwards. An active sprint must be closed first.' },
    { to: 'RETIRED', action: 'Retire project', explanation: 'The project leaves the dashboards and can only be read. Nothing is deleted, and you can restore it later. An active sprint must be closed first.' },
  ],
  RETIRED: [
    { to: 'ACTIVE', action: 'Restore project', explanation: 'The project becomes active again, with all its work.' },
    { to: 'CANCELLED', action: 'Cancel project', explanation: 'The project is closed for good and cannot be restored afterwards.' },
  ],
}

export function ProjectOverview() {
  const { project, projectId, can, permissions } = useProject()
  const names = useNames(projectId)
  const metrics = useProjectQueries(projectId).metrics
  const [editing, setEditing] = useState(false)
  const [step, setStep] = useState<Step | null>(null)
  const change = useChange(
    (to: ProjectStatus) => data(api.PATCH('/projects/{projectId}/status', { params: { path: { projectId } }, body: { newStatus: to } })),
    () => setStep(null),
  )
  const steps = permissions.canChangeProjectStatus ? (STEPS[project.status ?? 'CANCELLED'] ?? []).filter((s) => s.to !== 'ACTIVE' || !permissions.departmentInactive) : []
  const open = (next: Step | null) => { change.reset(); setStep(next) }
  const m = metrics.data

  return (
    <>
      <Intro>The project at a glance: what it is for, how far it is and when it should be finished. Start, complete or retire it here.</Intro>
      <div className="overview">
        <section aria-labelledby="about">
          <h2 id="about">About this project</h2>
          <p className="prose">{project.description || 'No description yet.'}</p>
          <div className="actions">
            {can('UPDATE_PROJECT_METADATA') && <button type="button" className="button-quiet" onClick={() => setEditing(true)}>Edit details</button>}
            {steps.map((s) => <button key={s.to} type="button" className={s.to === 'CANCELLED' || s.to === 'RETIRED' ? 'button-quiet' : ''} onClick={() => open(s)}>{s.action}</button>)}
          </div>
        </section>
        <section aria-labelledby="facts">
          <h2 id="facts">Facts</h2>
          <ErrorNote error={metrics.error} onRetry={() => void metrics.refetch()} />
          {/* completionPercentage counts points only, so it stays 0 for a project without estimates and is not shown */}
          <dl className="details">
            {m && <><dt>Completed</dt><dd>{m.itemsByStatus?.COMPLETED ?? 0} of {m.totalWorkItems} work items</dd></>}
            {Boolean(m?.totalEstimationPoints) && m && <><dt>Points</dt><dd>{m.completedEstimationPoints} of {m.totalEstimationPoints}</dd></>}
            {m && <><dt>Active sprint</dt><dd>{m.activeSprintId ? <Link to={`/projects/${projectId}/sprints/${m.activeSprintId}`}>{m.activeSprintName}</Link> : 'None'}</dd></>}
            <dt>Start</dt><dd>{project.startDate ? longDate(project.startDate) : 'Not set'}</dd>
            <dt>Target end</dt><dd>{project.targetEndDate ? longDate(project.targetEndDate) : 'Not set'}</dd>
            {project.actualCompletionDate && <><dt>Completed on</dt><dd>{longDate(project.actualCompletionDate)}</dd></>}
            <dt>Created by</dt><dd>{names.of(project.createdByEmpId)}</dd>
          </dl>
        </section>
      </div>
      {editing && <Dialog title="Edit details" onClose={() => setEditing(false)}><ProjectForm project={project} onClose={() => setEditing(false)} /></Dialog>}
      {step && (
        <Dialog title={`${step.action}?`} onClose={() => open(null)}>
          <ErrorNote error={change.error} />
          <p>{step.explanation}</p>
          <div className="actions">
            <button type="button" disabled={change.isPending} onClick={() => change.mutate(step.to)}>{step.action}</button>
            <button type="button" className="button-quiet" onClick={() => open(null)}>Keep as it is</button>
          </div>
        </Dialog>
      )}
    </>
  )
}
