import { useEffect, useState } from 'react'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { Link, NavLink } from 'react-router'
import { api, data } from '../../api/client'
import { useProject, useProjectQueries } from '../../work/project'

/** The same way around the project on all its pages, also on the page of one item or one sprint. */
export function ProjectTabs({ guide = true }: { guide?: boolean }) {
  const { projectId, can } = useProject()
  const base = `/projects/${projectId}`
  return (
    <>
      <nav className="tabs" aria-label="Project">
        <div className="wide">
          <NavLink to={base} end>Overview</NavLink>
          <NavLink to={`${base}/members`}>People</NavLink>
          <NavLink to={`${base}/work-items`}>Work</NavLink>
          <NavLink to={`${base}/sprints`}>Sprints</NavLink>
          <NavLink to={`${base}/history`}>Audit log</NavLink>
        </div>
      </nav>
      {guide && can('MANAGE_MEMBERS') && can('MANAGE_SPRINTS') && can('ASSIGN_WORK_ITEMS') && <Guide key={projectId} />}
    </>
  )
}

/** From an empty project to a running sprint: what is done, and one button for what comes next. */
function Guide() {
  const { projectId, project } = useProject()
  const base = `/projects/${projectId}`
  const hiddenKey = `worktrack.guide.${projectId}`
  const [hidden, setHidden] = useState(() => localStorage.getItem(hiddenKey) === 'hidden')
  const metrics = useProjectQueries(projectId).metrics
  const members = useQuery({
    queryKey: ['project', projectId, 'members', 'all'],
    queryFn: () => data(api.GET('/projects/{projectId}/members', { params: { path: { projectId }, query: { size: 100 } } })),
  })
  const sprints = useOpenSprints(projectId)
  const sprint = sprints.data?.[0] // the active one comes first
  const count = (query: { sprintId: number; open?: boolean; unassigned?: boolean }) => data(api.GET('/projects/{projectId}/work-items', { params: { path: { projectId }, query: { ...query, size: 1 } } })).then((p) => p.totalElements ?? 0)
  const cards = useQuery({
    queryKey: ['work', projectId, 'guide', sprint?.id],
    queryFn: async () => {
      if (!sprint) return { all: 0, unassigned: 0 }
      const [all, unassigned] = await Promise.all([count({ sprintId: sprint.id! }), count({ sprintId: sprint.id!, open: true, unassigned: true })])
      return { all, unassigned }
    },
    enabled: Boolean(sprints.data),
    placeholderData: keepPreviousData, // the strip must not vanish and come back, which would move the page under the pointer
  })
  const loaded = Boolean(metrics.data && members.data && sprints.data && cards.data)
  const finished = loaded && (members.data?.totalElements ?? 0) > 1 && Boolean(cards.data?.all) && cards.data?.unassigned === 0 && sprint?.state === 'ACTIVE' && project.status !== 'DRAFT'
  const doneKey = `${hiddenKey}.done`
  useEffect(() => {
    if (finished) localStorage.setItem(doneKey, '1')
    else if (loaded) localStorage.removeItem(doneKey)
  }, [doneKey, finished, loaded])
  // Its place is kept while it loads, unless it was finished before, so that the page does not move under the pointer
  if (!metrics.data || !members.data || !sprints.data || !cards.data) return hidden || localStorage.getItem(doneKey) || metrics.error || members.error || sprints.error || cards.error ? null : <div className="guide"><div className="wide" /></div>

  const plan = `${base}/work-items?view=plan`
  const planned = (cards.data.all) > 0
  const running = sprint?.state === 'ACTIVE'
  const draft = project.status === 'DRAFT'
  const steps = [
    { name: 'Add people', done: (members.data.totalElements ?? 0) > 1, to: `${base}/members?open=add`, action: 'Add people' },
    { name: 'Add cards', done: (metrics.data.totalWorkItems ?? 0) > 0, to: `${base}/work-items`, action: 'Add cards' },
    { name: 'Plan a sprint', done: planned, to: sprint ? plan : `${plan}&open=sprint`, action: sprint ? 'Drag cards into the sprint' : 'Create a sprint' },
    { name: 'Assign', done: planned && cards.data.unassigned === 0, to: sprint ? `${plan}&open=assign:${sprint.id}` : plan, action: 'Assign people' },
    { name: 'Start', done: running && !draft, to: draft ? `${base}?open=start` : sprint ? `${plan}&open=start:${sprint.id}` : plan, action: draft ? 'Start project' : 'Start sprint' },
  ]
  const next = steps.find((s) => !s.done)
  if (!next) return null
  const hide = (value: boolean) => { setHidden(value); if (value) localStorage.setItem(hiddenKey, 'hidden'); else localStorage.removeItem(hiddenKey) }
  if (hidden) return <div className="wide guide-hidden"><button type="button" className="button-text" onClick={() => hide(false)}>Show next steps</button></div>
  return (
    <section className="guide" aria-label="Next steps">
      <div className="wide">
        <ol>
          {steps.map((step, i) => (
            <li key={step.name} className={step.done ? 'guide-done' : step === next ? 'guide-next' : undefined} aria-current={step === next ? 'step' : undefined}>
              <Link to={step.to}><span aria-hidden="true">{step.done ? '✓' : i + 1}</span>{step.name}{step.done && <span className="sr-only"> (done)</span>}</Link>{step === next && <small>Step {i + 1} of {steps.length}</small>}
            </li>
          ))}
        </ol>
        <Link className="button-link" to={next.to}>{next.action}</Link>
        <button type="button" className="button-text" onClick={() => hide(true)}>Hide</button>
      </div>
    </section>
  )
}

/** Active first, then the planned ones by date. */
export function useOpenSprints(projectId: number) {
  return useQuery({
    queryKey: ['project', projectId, 'sprints', 'open'],
    queryFn: async () => (await Promise.all((['ACTIVE', 'PLANNED'] as const).map((state) => data(api.GET('/projects/{projectId}/sprints', { params: { path: { projectId }, query: { state, size: 100, sort: 'startDate,asc' } } }))))).flatMap((p) => p.content ?? []),
  })
}
