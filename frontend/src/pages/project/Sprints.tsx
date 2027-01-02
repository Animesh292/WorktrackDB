import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { api, data } from '../../api/client'
import { Dialog, ErrorNote, Intro, Loading, Pager, usePage } from '../../components/ui'
import { percent } from '../../work/health'
import { longDate } from '../../work/dates'
import { useProject } from '../../work/project'
import { localToday, SPRINT_STATE, timeLeft, type Sprint } from '../../work/sprint'
import { SprintForm } from './SprintForm'

export function Sprints() {
  const { projectId, can } = useProject()
  const page = usePage()
  const [creating, setCreating] = useState(false)
  const plan = `/projects/${projectId}/work-items?view=plan`
  const load = (query: { state?: 'ACTIVE' | 'PLANNED'; page?: number; size: number; sort: string }) => data(api.GET('/projects/{projectId}/sprints', { params: { path: { projectId }, query } }))
  const sprints = useQuery({ queryKey: ['project', projectId, 'sprints', page], queryFn: () => load({ page, size: 20, sort: 'startDate,desc' }) })
  const active = useQuery({ queryKey: ['project', projectId, 'sprints', 'ACTIVE'], queryFn: () => load({ state: 'ACTIVE', size: 1, sort: 'id,asc' }) })
  const current = active.data?.content?.[0]
  const others = sprints.data?.content?.filter((s) => s.id !== current?.id) ?? []

  return (
    <section aria-labelledby="sprints">
      <div className="title-row">
        <h2 id="sprints">Sprints</h2>
        {can('MANAGE_SPRINTS') && <button type="button" onClick={() => setCreating(true)}>New sprint</button>}
      </div>
      <Intro>Pick cards, assign people, start. One sprint runs at a time. <Link to={plan}>Open the plan</Link></Intro>
      <ErrorNote error={sprints.error ?? active.error} onRetry={() => { void sprints.refetch(); void active.refetch() }} />
      {sprints.isPending && <Loading />}
      {sprints.data?.totalElements === 0 && <p className="empty-state"><strong>No sprint is planned yet</strong>{can('MANAGE_SPRINTS') ? 'A name, a first and a last day are enough to begin.' : 'A project manager plans the first one.'}</p>}
      {current && (
        <Current sprint={current} />
      )}
      <ul className="project-list" aria-label="All sprints">{others.map((sprint) => <Row key={sprint.id} sprint={sprint} />)}</ul>
      {sprints.data && <Pager data={sprints.data} />}
      {creating && <Dialog title="New sprint" onClose={() => setCreating(false)}><SprintForm onClose={() => setCreating(false)} /></Dialog>}
    </section>
  )
}

/** The running sprint, with how far it is. */
function Current({ sprint }: { sprint: Sprint }) {
  const { projectId } = useProject()
  const report = useQuery({ queryKey: ['project', projectId, 'sprint', sprint.id], queryFn: () => data(api.GET('/projects/{projectId}/sprints/{sprintId}/report', { params: { path: { projectId, sprintId: sprint.id! } } })) })
  const { totalItems = 0, completedItems = 0, cancelledItems = 0 } = report.data?.figures ?? {}
  return (
    <Link className="current-sprint" to={`/projects/${projectId}/sprints/${sprint.id}`}>
      <span className="current-head"><strong>{sprint.name}</strong><span className="status tone-in_progress">Active</span></span>
      <span>{[sprint.startDate && sprint.endDate && `${longDate(sprint.startDate)} to ${longDate(sprint.endDate)}`, timeLeft(sprint, localToday()), sprint.goal].filter(Boolean).join('. ')}</span>
      <span className="bar" aria-hidden="true"><i style={{ width: `${percent(completedItems + cancelledItems, totalItems)}%` }} /></span>
      <span>{report.data ? `${completedItems} of ${totalItems} items completed` : ' '}</span>
    </Link>
  )
}

function Row({ sprint }: { sprint: Sprint }) {
  const state = SPRINT_STATE[sprint.state ?? 'PLANNED']
  return (
    <li>
      <span className={`status tone-${state.tone}`}>{state.label}</span>
      <div><Link to={`/projects/${sprint.projectId}/sprints/${sprint.id}`}>{sprint.name}</Link></div>
      <span className="when">{sprint.startDate && longDate(sprint.startDate)} to {sprint.endDate && longDate(sprint.endDate)}</span>
    </li>
  )
}
