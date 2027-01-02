import { useState } from 'react'
import { keepPreviousData, useQueries } from '@tanstack/react-query'
import { Link } from 'react-router'
import { api, data } from '../../../api/client'
import { Team } from '../../../components/Person'
import { Dialog, ErrorNote, Loading } from '../../../components/ui'
import { shortDate } from '../../../work/dates'
import type { Item } from '../../../work/item'
import { useNames } from '../../../work/names'
import { useProject } from '../../../work/project'
import { localToday, SPRINT_STATE, timeLeft } from '../../../work/sprint'
import { AssignPeople } from '../AssignPeople'
import { useOpenSprints } from '../ProjectTabs'
import { SprintForm } from '../SprintForm'
import { ChangeState } from '../SprintPage'
import { useOpen } from '../useOpen'
import { Lanes, type Draft, type Lane } from './Lanes'
import { ViewRow } from './ViewRow'

const BACKLOG = 'backlog'
const STEP = 50
const points = (items: Item[]) => items.reduce((sum, item) => sum + (item.estimationPoints ?? 0), 0)

/** The backlog beside the sprints. Dropping a card plans it into a sprint or takes it out. */
export function Plan() {
  const { projectId, can } = useProject()
  const { kind, id, open, close } = useOpen()
  const names = useNames(projectId)
  const [sizes, setSizes] = useState<Record<string, number>>({})
  const manage = can('MANAGE_SPRINTS')
  const assign = manage && can('ASSIGN_WORK_ITEMS')
  const sprints = useOpenSprints(projectId)
  const places = [BACKLOG, ...(sprints.data?.map((s) => String(s.id)) ?? [])]
  const pages = useQueries({
    queries: places.map((place) => {
      const query = { ...(place === BACKLOG ? { unplanned: true } : { sprintId: Number(place) }), open: true, size: sizes[place] ?? STEP, sort: 'boardPosition,itemNumber,asc' }
      return { queryKey: ['work', projectId, 'plan', query], queryFn: () => data(api.GET('/projects/{projectId}/work-items', { params: { path: { projectId }, query } })), placeholderData: keepPreviousData }
    }),
  })
  const create = (sprintId?: number) => (draft: Draft) => data(api.POST('/projects/{projectId}/work-items', { params: { path: { projectId } }, body: { ...draft, sprintId } }))
  const move = (item: Item, from: string, to: string) => to === BACKLOG
    ? data(api.DELETE('/projects/{projectId}/sprints/{sprintId}/work-items/{itemId}', { params: { path: { projectId, sprintId: Number(from), itemId: item.id! } } }))
    : data(api.POST('/projects/{projectId}/sprints/{sprintId}/work-items', { params: { path: { projectId, sprintId: Number(to) } }, body: { workItemIds: [item.id!] } }))

  const running = sprints.data?.some((s) => s.state === 'ACTIVE')
  const lanes = places.map((place, i): Lane => {
    const page = pages[i]!.data
    const items = page?.content ?? []
    const total = page?.totalElements ?? 0
    const sprint = sprints.data?.find((s) => String(s.id) === place)
    const sum = total <= items.length ? points(items) : 0
    const size = <span className="lane-count">{total}<span className="sr-only"> open cards</span>{sum > 0 && `, ${sum} ${sum === 1 ? 'pt' : 'pts'}`}</span>
    const common = { id: place, items, total, loading: pages[i]!.isPending, more: total > items.length && items.length > 0 ? () => setSizes((old) => ({ ...old, [place]: (old[place] ?? STEP) + STEP })) : undefined }
    if (!sprint) return { ...common, title: 'Backlog', tone: 'backlog', empty: sprints.data?.length ? 'Every open item is in a sprint.' : 'No open cards yet.', create: can('CREATE_WORK_ITEMS') ? create() : undefined, head: <><h3>Backlog</h3>{size}<p>Not in a sprint yet. Most important on top.</p></> }
    const state = SPRINT_STATE[sprint.state ?? 'PLANNED']
    return {
      ...common, title: sprint.name ?? '', tone: state.tone, empty: manage ? 'Drop cards here to plan them.' : 'Nothing is planned yet.', create: manage ? create(sprint.id) : undefined,
      head: (
        <>
          <h3><Link to={`/projects/${projectId}/sprints/${sprint.id}`}>{sprint.name}</Link></h3><span className={`status tone-${state.tone}`}>{state.label}</span>{size}
          <p>{[sprint.startDate && sprint.endDate && `${shortDate(sprint.startDate)} to ${shortDate(sprint.endDate)}`, timeLeft(sprint, localToday()), sprint.goal].filter(Boolean).join('. ')}</p>
          <Team items={items} names={names} />
          {manage && (
            <div className="lane-tools">
              {assign && items.length > 0 && <button type="button" className="button-quiet" onClick={() => open(`assign:${sprint.id}`)}>Assign people<span className="sr-only"> to {sprint.name}</span></button>}
              {sprint.state === 'PLANNED' && items.length > 0 && !running && <button type="button" className="button-quiet" onClick={() => open(`start:${sprint.id}`)}>Start sprint<span className="sr-only"> {sprint.name}</span></button>}
            </div>
          )}
        </>
      ),
    }
  })
  const chosen = sprints.data?.find((s) => s.id === id)
  const failed = pages.find((p) => p.error)

  return (
    <>
      <ViewRow legend text={!manage ? 'The backlog and the sprints. Most important on top.' : sprints.data?.length === 0 ? 'Create a sprint, then drag cards into it.' : 'Drag cards from the backlog into a sprint, then assign people.'}>
        {manage && <button type="button" className="button-quiet" onClick={() => open('sprint')}>New sprint</button>}
      </ViewRow>
      <ErrorNote error={sprints.error ?? failed?.error} onRetry={() => { void sprints.refetch(); pages.forEach((p) => void p.refetch()) }} />
      {sprints.isPending ? <Loading /> : <Lanes key={projectId} lanes={lanes} layout="plan" mayEnter={() => manage} move={move} />}
      {kind === 'sprint' && manage && <Dialog title="New sprint" onClose={close}><SprintForm stay onClose={close} /></Dialog>}
      {kind === 'assign' && assign && chosen && <AssignPeople sprint={chosen} onClose={close} />}
      {kind === 'start' && manage && chosen && <ChangeState sprint={chosen} kind="start" unfinished={0} onClose={close} />}
    </>
  )
}
