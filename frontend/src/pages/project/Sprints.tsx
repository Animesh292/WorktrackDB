import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { api, data } from '../../api/client'
import { Dialog, ErrorNote, Intro, Loading, Pager, usePage } from '../../components/ui'
import { longDate } from '../../work/dates'
import { useProject } from '../../work/project'
import { localToday, SPRINT_STATE, timeLeft, type Sprint } from '../../work/sprint'
import { SprintForm } from './SprintForm'

export function Sprints() {
  const { projectId, can } = useProject()
  const page = usePage()
  const [creating, setCreating] = useState(false)
  const load = (query: { state?: 'ACTIVE' | 'PLANNED'; page?: number; size: number; sort: string }) => data(api.GET('/projects/{projectId}/sprints', { params: { path: { projectId }, query } }))
  const sprints = useQuery({ queryKey: ['project', projectId, 'sprints', page], queryFn: () => load({ page, size: 20, sort: 'startDate,desc' }) })
  const active = useQuery({ queryKey: ['project', projectId, 'sprints', 'ACTIVE'], queryFn: () => load({ state: 'ACTIVE', size: 1, sort: 'id,asc' }) })
  const current = active.data?.content?.[0]

  return (
    <section aria-labelledby="sprints">
      <div className="title-row">
        <h2 id="sprints">Sprints</h2>
        {can('MANAGE_SPRINTS') && <button type="button" onClick={() => setCreating(true)}>New sprint</button>}
      </div>
      <Intro>A sprint is a short period, usually one to four weeks, in which the team finishes a chosen set of work items. One sprint runs at a time. <Link to={`/projects/${projectId}/work-items?view=plan`}>Plan them by dragging cards</Link>.</Intro>
      <ErrorNote error={sprints.error ?? active.error} onRetry={() => { void sprints.refetch(); void active.refetch() }} />
      {sprints.isPending && <Loading />}
      {sprints.data?.totalElements === 0 && <p>No sprint is planned yet.</p>}
      {current && (
        <Link className="current-sprint" to={`/projects/${projectId}/sprints/${current.id}`}>
          <strong>{current.name}</strong>
          <span>{[timeLeft(current, localToday()), current.goal].filter(Boolean).join('. ')}</span>
        </Link>
      )}
      <ul className="project-list" aria-label="All sprints">{sprints.data?.content?.map((sprint) => <Row key={sprint.id} sprint={sprint} />)}</ul>
      {sprints.data && <Pager data={sprints.data} />}
      {creating && <Dialog title="New sprint" onClose={() => setCreating(false)}><SprintForm onClose={() => setCreating(false)} /></Dialog>}
    </section>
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
