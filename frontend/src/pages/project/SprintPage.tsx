import { useState, type FormEvent } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Link, useParams } from 'react-router'
import { api, data } from '../../api/client'
import { Hero } from '../../components/Hero'
import { ItemRow } from '../../components/ItemRow'
import { Team } from '../../components/Person'
import { Progress } from '../../components/Progress'
import { Dialog, ErrorNote, Loading, Pager, SelectField, usePage } from '../../components/ui'
import { longDate } from '../../work/dates'
import { points } from '../../work/item'
import { useNames } from '../../work/names'
import { useChange, useProject } from '../../work/project'
import { localToday, SPRINT_STATE, timeLeft, type Sprint } from '../../work/sprint'
import { AssignPeople, useSprintCards } from './AssignPeople'
import { ProjectTabs } from './ProjectTabs'
import { SprintForm } from './SprintForm'

export function SprintPage() {
  const { sprintId } = useParams()
  return <OneSprint key={sprintId} sprintId={Number(sprintId)} />
}

function OneSprint({ sprintId }: { sprintId: number }) {
  const { project, projectId, can } = useProject()
  const page = usePage()
  const path = { projectId, sprintId }
  const valid = Number.isInteger(sprintId) && sprintId > 0
  const report = useQuery({ queryKey: ['project', projectId, 'sprint', sprintId], queryFn: () => data(api.GET('/projects/{projectId}/sprints/{sprintId}/report', { params: { path } })), enabled: valid })
  const items = useQuery({
    queryKey: ['work', projectId, 'sprint', sprintId, page],
    queryFn: () => data(api.GET('/projects/{projectId}/sprints/{sprintId}/work-items', { params: { path, query: { page, size: 20, sort: 'itemNumber,asc' } } })),
    enabled: valid,
  })
  const [dialog, setDialog] = useState<'edit' | 'add' | 'assign' | 'start' | 'complete' | 'cancel' | null>(null)
  const close = () => setDialog(null)
  const names = useNames(projectId)
  const cards = useSprintCards(projectId, sprintId)
  const remove = useChange((itemId: number) => data(api.DELETE('/projects/{projectId}/sprints/{sprintId}/work-items/{itemId}', { params: { path: { ...path, itemId } } })))
  const back = <><Link to={`/projects/${projectId}`}>{project.name}</Link>, <Link to={`/projects/${projectId}/sprints`}>Sprints</Link></>
  const sprint = report.data?.sprint
  if (!valid) return <Hero place={back} title="Sprint not found" />
  if (!sprint) return <Hero place={back} title={report.error ? 'This sprint cannot be shown' : 'Loading the sprint…'}><ErrorNote error={report.error} onRetry={() => void report.refetch()} /></Hero>

  const figures = report.data?.figures ?? {}
  const done = (figures.completedItems ?? 0) + (figures.cancelledItems ?? 0)
  const total = figures.totalItems ?? 0
  const state = SPRINT_STATE[sprint.state ?? 'PLANNED']
  const open = sprint.state === 'PLANNED' || sprint.state === 'ACTIVE'
  const manage = can('MANAGE_SPRINTS') && open
  const left = timeLeft(sprint, localToday())

  return (
    <>
      <Hero compact back={{ to: `/projects/${projectId}/work-items?view=plan`, label: 'Back to plan' }} place={back} title={sprint.name ?? ''}>
        <p className="hero-status">
          <span className={`status tone-${state.tone}`}>{state.label}</span> {sprint.startDate && longDate(sprint.startDate)} to {sprint.endDate && longDate(sprint.endDate)}{left && `. ${left}`}
        </p>
        <Progress done={done} total={total} label="Finished items" />
        <p>
          {total === 0 ? (open ? 'No items yet.' : 'It had no items.') : `${figures.completedItems} of ${total} items completed${figures.cancelledItems ? `, ${figures.cancelledItems} cancelled` : ''}.`}
          {Boolean(figures.totalPoints) && ` ${figures.completedPoints} of ${figures.totalPoints} points.`}
          {report.data?.finalFigures && Boolean(figures.unfinishedItems) && (
            <> {figures.unfinishedItems} unfinished went to {figures.unfinishedMovedToSprintId ? <Link to={`/projects/${projectId}/sprints/${figures.unfinishedMovedToSprintId}`}>another sprint</Link> : 'the backlog'}.</>
          )}
        </p>
        {manage && (
          <div className="actions">
            {sprint.state === 'PLANNED' && <button type="button" className="button-light" onClick={() => setDialog('start')}>Start sprint</button>}
            {sprint.state === 'ACTIVE' && <button type="button" className="button-light" onClick={() => setDialog('complete')}>Complete sprint</button>}
            <button type="button" className="button-quiet" onClick={() => setDialog('edit')}>Edit</button>
            <button type="button" className="button-quiet" onClick={() => setDialog('cancel')}>Cancel sprint</button>
          </div>
        )}
      </Hero>
      <ProjectTabs />
      <div className="wide page split sprint-page">
        {(sprint.goal || open) && <div className="aside">
        {sprint.goal && <section aria-labelledby="goal"><h2 id="goal">Goal</h2><p className="prose">{sprint.goal}</p></section>}
        {open && (
          <section aria-labelledby="team">
            <div className="title-row">
              <h2 id="team">Team</h2>
              {manage && can('ASSIGN_WORK_ITEMS') && <button type="button" className="button-quiet" onClick={() => setDialog('assign')}>Assign people</button>}
            </div>
            {cards.data?.content?.length ? <Team items={cards.data.content} names={names} /> : <p className="hint">Add items, then assign people to them.</p>}
          </section>
        )}
        </div>}
        <section aria-labelledby="items">
          <div className="title-row">
            <h2 id="items">{open ? 'Items' : 'Finished in this sprint'}</h2>
            {manage && <button type="button" onClick={() => setDialog('add')}>Add items</button>}
          </div>
          <ErrorNote error={remove.error ?? items.error} />
          {items.isPending && <Loading />}
          {items.data?.totalElements === 0 && <p>{open ? 'Nothing is planned for this sprint yet.' : 'Nothing was finished.'}</p>}
          <ul className="item-list" aria-label="Items of this sprint">
            {items.data?.content?.map((item) => (
              <ItemRow key={item.id} item={item}>
                {manage && <button type="button" className="button-quiet" aria-label={`Take ${item.itemKey} out of the sprint`} disabled={remove.isPending} onClick={() => remove.mutate(item.id!)}>Take out</button>}
              </ItemRow>
            ))}
          </ul>
          {items.data && <Pager data={items.data} />}
        </section>
      </div>
      {dialog === 'edit' && <Dialog title="Edit sprint" onClose={close}><SprintForm sprint={sprint} onClose={close} /></Dialog>}
      {dialog === 'assign' && <AssignPeople sprint={sprint} onClose={close} />}
      {dialog === 'add' && <AddItems sprint={sprint} onClose={close} />}
      {(dialog === 'start' || dialog === 'complete' || dialog === 'cancel') && <ChangeState sprint={sprint} kind={dialog} unfinished={figures.unfinishedItems ?? 0} onClose={close} />}
    </>
  )
}

const KINDS = {
  start: { action: 'Start sprint', text: 'A project has one active sprint at a time. All members are notified.' },
  complete: { action: 'Complete sprint', text: 'The sprint is closed for good and its figures are kept. All members are notified.' },
  cancel: { action: 'Cancel sprint', text: 'The sprint is closed for good. Unfinished items go back to the backlog. All members are notified.' },
}

export function ChangeState({ sprint, kind, unfinished, onClose }: { sprint: Sprint; kind: keyof typeof KINDS; unfinished: number; onClose: () => void }) {
  const { projectId } = useProject()
  const params = { path: { projectId, sprintId: sprint.id! } }
  const [target, setTarget] = useState('')
  const planned = useQuery({
    queryKey: ['project', projectId, 'sprints', 'PLANNED'],
    queryFn: () => data(api.GET('/projects/{projectId}/sprints', { params: { path: { projectId }, query: { state: 'PLANNED', size: 100, sort: 'startDate,asc' } } })),
    enabled: kind === 'complete',
  })
  const change = useChange(() => {
    if (kind === 'start') return data(api.POST('/projects/{projectId}/sprints/{sprintId}/start', { params }))
    if (kind === 'cancel') return data(api.POST('/projects/{projectId}/sprints/{sprintId}/cancel', { params }))
    return data(api.POST('/projects/{projectId}/sprints/{sprintId}/complete', { params, body: { targetSprintId: target ? Number(target) : undefined } }))
  }, onClose)
  const { action, text } = KINDS[kind]
  const submit = (event: FormEvent) => { event.preventDefault(); change.mutate(undefined) }
  return (
    <Dialog title={`${action}?`} onClose={onClose}>
      <form onSubmit={submit}>
        <ErrorNote error={change.error ?? planned.error} />
        <p>{text}</p>
        {kind === 'complete' && unfinished > 0 && (
          <SelectField label={`Move the ${unfinished} unfinished ${unfinished === 1 ? 'item' : 'items'} to`} value={target} onChange={(e) => setTarget(e.target.value)}>
            <option value="">The backlog</option>
            {planned.data?.content?.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
          </SelectField>
        )}
        <div className="actions">
          <button type="submit" disabled={change.isPending}>{change.isPending ? 'Saving…' : action}</button>
          <button type="button" className="button-quiet" onClick={onClose}>Not now</button>
        </div>
      </form>
    </Dialog>
  )
}

/** Shows the backlog page by page and keeps what was ticked on the other pages. */
function AddItems({ sprint, onClose }: { sprint: Sprint; onClose: () => void }) {
  const { projectId } = useProject()
  const [page, setPage] = useState(0)
  const [chosen, setChosen] = useState<number[]>([])
  const backlog = useQuery({
    queryKey: ['work', projectId, 'backlog', page],
    queryFn: () => data(api.GET('/projects/{projectId}/backlog', { params: { path: { projectId }, query: { page, size: 50, sort: 'itemNumber,desc' } } })),
  })
  const add = useChange(() => data(api.POST('/projects/{projectId}/sprints/{sprintId}/work-items', { params: { path: { projectId, sprintId: sprint.id! } }, body: { workItemIds: chosen } })), onClose)
  const submit = (event: FormEvent) => { event.preventDefault(); add.mutate(undefined) }
  const open = backlog.data?.content?.filter((item) => item.status !== 'COMPLETED' && item.status !== 'CANCELLED') ?? []
  const pages = backlog.data?.totalPages ?? 0
  return (
    <Dialog title={`Add items to ${sprint.name}`} onClose={onClose}>
      <form onSubmit={submit}>
        <ErrorNote error={add.error ?? backlog.error} />
        {backlog.isPending && <Loading />}
        {backlog.data && open.length === 0 && <p>{pages > 1 ? 'No open item on this page.' : 'The backlog has no open items.'}</p>}
        <fieldset className="choices">
          <legend>Open items that are in no sprint</legend>
          {open.map((item) => (
            <label key={item.id}>
              <input type="checkbox" checked={chosen.includes(item.id!)} onChange={(e) => setChosen((old) => (e.target.checked ? [...old, item.id!] : old.filter((id) => id !== item.id)))} />
              <span>{item.title} <small>{item.itemKey}{item.estimationPoints != null && `, ${points(item.estimationPoints)}`}</small></span>
            </label>
          ))}
        </fieldset>
        {pages > 1 && (
          <div className="pager">
            <button type="button" className="button-quiet" disabled={page === 0} onClick={() => setPage(page - 1)}>Previous</button>
            <span>Page {page + 1} of {pages}</span>
            <button type="button" className="button-quiet" disabled={page + 1 >= pages} onClick={() => setPage(page + 1)}>Next</button>
          </div>
        )}
        {chosen.length > 200 && <p className="field-error">At most 200 items can be added at once.</p>}
        <div className="actions">
          <button type="submit" disabled={add.isPending || chosen.length === 0 || chosen.length > 200}>{chosen.length ? `Add ${chosen.length} ${chosen.length === 1 ? 'item' : 'items'}` : 'Add'}</button>
          <button type="button" className="button-quiet" onClick={onClose}>Cancel</button>
        </div>
      </form>
    </Dialog>
  )
}
