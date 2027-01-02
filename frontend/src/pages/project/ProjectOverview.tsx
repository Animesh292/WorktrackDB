import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { api, data } from '../../api/client'
import { ItemRow } from '../../components/ItemRow'
import { Track } from '../../components/Track'
import { Dialog, ErrorNote, Intro } from '../../components/ui'
import { longDate } from '../../work/dates'
import { useNames } from '../../work/names'
import { useChange, useProject, useProjectQueries, type ProjectStatus } from '../../work/project'
import { workLine } from '../../work/status'
import { ProjectForm } from './ProjectForm'
import { useOpen } from './useOpen'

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

/** How many late and blocked items the overview lists */
const SHOWN = 5

export function ProjectOverview() {
  const { project, projectId, can, permissions } = useProject()
  const names = useNames(projectId)
  const metrics = useProjectQueries(projectId).metrics
  const [editing, setEditing] = useState(false)
  const [chosen, setChosen] = useState<Step | null>(null)
  const link = useOpen()
  const members = useQuery({
    queryKey: ['project', projectId, 'members', 'all'],
    queryFn: () => data(api.GET('/projects/{projectId}/members', { params: { path: { projectId }, query: { size: 100 } } })),
  })
  const change = useChange(
    (to: ProjectStatus) => data(api.PATCH('/projects/{projectId}/status', { params: { path: { projectId } }, body: { newStatus: to } })),
    () => closeStep(),
  )
  const steps = permissions.canChangeProjectStatus ? (STEPS[project.status ?? 'CANCELLED'] ?? []).filter((s) => s.to !== 'ACTIVE' || !permissions.departmentInactive) : []
  const step = chosen ?? (link.kind === 'start' ? steps.find((s) => s.to === 'ACTIVE') ?? null : null)
  const open = (next: Step) => { change.reset(); setChosen(next) }
  function closeStep() { change.reset(); setChosen(null); if (link.kind) link.close() }
  const m = metrics.data
  const edit = can('UPDATE_PROJECT_METADATA')

  return (
    <>
      <Intro>{steps.length ? 'Goal, progress and dates. Start or close the project here.' : 'Goal, progress and dates.'}</Intro>
      {m && <div className="line-panel"><Track label="Work items of this project by status" {...workLine(m.itemsByStatus)} /></div>}
      <div className="split">
        <div>
        {!permissions.readOnly && Boolean(m?.totalWorkItems) && <Attention />}
        <section aria-labelledby="about">
          <div className="title-row">
            <h2 id="about">About this project</h2>
            {edit && <button type="button" className="button-quiet" onClick={() => setEditing(true)}>Edit details</button>}
          </div>
          <p className="prose">{project.description || 'No description yet.'}</p>
        </section>
        {steps.length > 0 && (
          <section aria-labelledby="close">
            <h2 id="close">{project.status === 'ACTIVE' ? 'Close the project' : 'Next for this project'}</h2>
            <div className="actions">{steps.map((s) => <button key={s.to} type="button" className={s.to === 'ACTIVE' ? '' : 'button-quiet'} onClick={() => open(s)}>{s.action}</button>)}</div>
          </section>
        )}
        </div>
        <section className="aside" aria-labelledby="facts">
          <h2 id="facts">Facts</h2>
          <ErrorNote error={metrics.error} onRetry={() => void metrics.refetch()} />
          {/* completionPercentage counts points only, so it stays 0 for a project without estimates and is not shown */}
          <dl className="details">
            {m && <><dt>Completed</dt><dd>{m.itemsByStatus?.COMPLETED ?? 0} of {m.totalWorkItems} work items</dd></>}
            {Boolean(m?.totalEstimationPoints) && m && <><dt>Points</dt><dd>{m.completedEstimationPoints} of {m.totalEstimationPoints}</dd></>}
            {m && <><dt>Active sprint</dt><dd>{m.activeSprintId ? <Link to={`/projects/${projectId}/sprints/${m.activeSprintId}`}>{m.activeSprintName}</Link> : 'None'}</dd></>}
            {members.data && <><dt>People</dt><dd><Link to={`/projects/${projectId}/members`}>{members.data.totalElements}</Link></dd></>}
            <dt>Start</dt><dd>{project.startDate ? longDate(project.startDate) : 'Not set'}</dd>
            <dt>Target end</dt><dd>{project.targetEndDate ? longDate(project.targetEndDate) : 'Not set'}</dd>
            {project.actualCompletionDate && <><dt>Completed on</dt><dd>{longDate(project.actualCompletionDate)}</dd></>}
            <dt>Created by</dt><dd>{names.of(project.createdByEmpId)}</dd>
          </dl>
        </section>
      </div>
      {editing && <Dialog title="Edit details" onClose={() => setEditing(false)}><ProjectForm project={project} onClose={() => setEditing(false)} /></Dialog>}
      {step && (
        <Dialog title={`${step.action}?`} onClose={closeStep}>
          <ErrorNote error={change.error} />
          <p>{step.explanation}</p>
          <div className="actions">
            <button type="button" disabled={change.isPending} onClick={() => change.mutate(step.to)}>{step.action}</button>
            <button type="button" className="button-quiet" onClick={closeStep}>Keep as it is</button>
          </div>
        </Dialog>
      )}
    </>
  )
}

/** What a person should look at first: late and blocked items, the earliest deadline on top. */
function Attention() {
  const { projectId } = useProject()
  const load = (query: { overdue?: boolean; status?: 'BLOCKED' }) => data(api.GET('/projects/{projectId}/work-items', { params: { path: { projectId }, query: { ...query, size: SHOWN, sort: 'dueDate,asc' } } }))
  const late = useQuery({ queryKey: ['work', projectId, 'late'], queryFn: () => load({ overdue: true }) })
  const blocked = useQuery({ queryKey: ['work', projectId, 'blocked'], queryFn: () => load({ status: 'BLOCKED' }) })
  if (!late.data || !blocked.data) return null
  const items = [...new Map([...(late.data.content ?? []), ...(blocked.data.content ?? [])].map((item) => [item.id, item])).values()].slice(0, SHOWN)
  const list = `/projects/${projectId}/work-items?view=list`
  return (
    <section aria-labelledby="attention">
      <div className="title-row">
        <h2 id="attention">Needs attention</h2>
        <p className="row-links">
          {Boolean(late.data.totalElements) && <Link to={`${list}&overdue=true`}>{late.data.totalElements} overdue</Link>}
          {Boolean(blocked.data.totalElements) && <Link to={`${list}&status=BLOCKED`}>{blocked.data.totalElements} blocked</Link>}
        </p>
      </div>
      {items.length === 0 && <p className="hint">Nothing is late or blocked.</p>}
      <ul className="item-list" aria-label="Needs attention">{items.map((item) => <ItemRow key={item.id} item={item} />)}</ul>
    </section>
  )
}
