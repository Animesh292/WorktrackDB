import { useState, type FormEvent } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Link, useParams } from 'react-router'
import { api, data } from '../../api/client'
import { useMe } from '../../auth/useMe'
import { ActivityList } from '../../components/ActivityList'
import { Hero } from '../../components/Hero'
import { ItemRow } from '../../components/ItemRow'
import { Journey } from '../../components/Track'
import { Dialog, ErrorNote, SelectField } from '../../components/ui'
import { longDate } from '../../work/dates'
import { PARENT_TYPES, points, PRIORITY_LABEL, stepLabel, TYPE_LABEL, useAssignees, type Item } from '../../work/item'
import { useBack } from '../../work/back'
import { useNames } from '../../work/names'
import { readOnlyReason, useChange, useProject } from '../../work/project'
import { LINE, STATUS_LABEL, type WorkStatus } from '../../work/status'
import { canEdit, nextSteps } from '../../work/steps'
import { Comments } from './Comments'
import { ItemEditor } from './ItemEditor'
import { ProjectTabs } from './ProjectTabs'

const STATIONS = LINE.map((status) => ({ label: STATUS_LABEL[status], tone: status.toLowerCase() }))

/** Every item starts with a fresh page, so that an error or an open form never belongs to another item. */
export function WorkItemPage() {
  const { itemId } = useParams()
  return <ItemPage key={itemId} itemId={Number(itemId)} />
}

function ItemPage({ itemId }: { itemId: number }) {
  const { project, projectId, can, permissions } = useProject()
  const me = useMe().data
  const names = useNames(projectId)
  const path = { projectId, itemId }
  const valid = Number.isInteger(itemId) && itemId > 0
  const item = useQuery({ queryKey: ['work', projectId, 'item', itemId], queryFn: () => data(api.GET('/projects/{projectId}/work-items/{itemId}', { params: { path } })), enabled: valid })
  const children = useQuery({ queryKey: ['work', projectId, 'children', itemId], queryFn: () => data(api.GET('/projects/{projectId}/work-items/{itemId}/children', { params: { path } })), enabled: valid })
  const sprintId = item.data?.sprintId
  const sprint = useQuery({
    queryKey: ['project', projectId, 'sprint-name', sprintId],
    queryFn: () => data(api.GET('/projects/{projectId}/sprints/{sprintId}', { params: { path: { projectId, sprintId: sprintId! } } })),
    enabled: Boolean(sprintId),
  })
  const [dialog, setDialog] = useState<'edit' | 'assign' | 'child' | 'cancel' | null>(null)
  const move = useChange(
    (newStatus: WorkStatus) => data(api.PATCH('/projects/{projectId}/work-items/{itemId}/status', { params: { path }, body: { newStatus } })),
    () => setDialog(null),
  )
  const toWork = useBack(projectId)
  const back = <><Link to={`/projects/${projectId}`}>{project.name}</Link>, <Link to={`/projects/${projectId}/work-items`}>Work</Link></>
  if (!valid) return <Hero compact back={toWork} place={back} title="Work item not found" />
  if (!item.data) return <Hero compact back={toWork} place={back} title={item.error ? 'This item cannot be shown' : 'Loading the item…'}><ErrorNote error={item.error} onRetry={() => void item.refetch()} /></Hero>

  const it = item.data
  const status = it.status ?? 'BACKLOG'
  const steps = nextSteps(it, can, me?.empId)
  const blocked = status === 'BLOCKED'
  const parentOfSomething = it.type && Object.values(PARENT_TYPES).some((types) => types.includes(it.type!))

  return (
    <>
      <Hero compact back={toWork} place={<>{back}, {it.itemKey}</>} title={it.title ?? ''}>
        {status === 'CANCELLED'
          ? <p className="hero-status"><span className="status tone-cancelled">Cancelled</span></p>
          : <Journey stations={STATIONS} at={LINE.indexOf(blocked ? 'IN_PROGRESS' : status)} siding={blocked ? { label: 'Blocked', tone: 'blocked', after: LINE.indexOf('IN_PROGRESS') } : undefined} />}
        {steps.length > 0 && (
          <div className="actions" role="group" aria-label="Move this item">
            {steps.map((to, i) => (
              <button key={to} type="button" className={i === 0 ? 'button-light' : 'button-quiet'} disabled={move.isPending}
                onClick={() => { move.reset(); if (to === 'CANCELLED') setDialog('cancel'); else move.mutate(to) }}>
                {stepLabel(status, to)}
              </button>
            ))}
          </div>
        )}
        {dialog !== 'cancel' && <ErrorNote error={move.error} />}
        {permissions.readOnly && <p className="hero-status">{readOnlyReason(project, permissions)}</p>}
      </Hero>
      <ProjectTabs guide={false} />

      <div className="wide page split item-page">
        <div>
          <section aria-labelledby="description">
            <div className="title-row">
              <h2 id="description">Description</h2>
              {canEdit(it, can, me?.empId) && <button type="button" className="button-quiet" onClick={() => setDialog('edit')}>Edit</button>}
            </div>
            <p className="prose">{it.description || 'No description yet.'}</p>
          </section>
          {it.acceptanceCriteria && <section aria-labelledby="done"><h2 id="done">Done when</h2><p className="prose">{it.acceptanceCriteria}</p></section>}
        </div>
        <div className="item-side">
        <section className="aside" aria-labelledby="facts">
          <h2 id="facts">Facts</h2>
          <dl className="details">
            <dt>Assignee</dt>
            <dd>
              {it.assigneeEmpId ? names.of(it.assigneeEmpId) : 'Nobody'}{it.assigneeEmpId && it.assigneeEmpId === me?.empId && ' (you)'}
              {can('ASSIGN_WORK_ITEMS') && <button type="button" className="button-text beside" onClick={() => setDialog('assign')}>Change assignee</button>}
            </dd>
            <dt>Type</dt><dd>{it.type && TYPE_LABEL[it.type]}</dd>
            <dt>Priority</dt><dd>{it.priority && PRIORITY_LABEL[it.priority]}</dd>
            <dt>Estimate</dt><dd>{it.estimationPoints == null ? 'None' : points(it.estimationPoints)}</dd>
            {it.startDate && <><dt>Start</dt><dd>{longDate(it.startDate)}</dd></>}
            <dt>Due</dt><dd>{it.dueDate ? longDate(it.dueDate) : 'Not set'}</dd>
            {it.parentId && <><dt>Belongs to</dt><dd><Link to={`/projects/${projectId}/work-items/${it.parentId}`}>{it.parentKey} {it.parentTitle}</Link></dd></>}
            <dt>Sprint</dt><dd>{sprintId ? <Link to={`/projects/${projectId}/sprints/${sprintId}`}>{sprint.data?.name ?? 'Open the sprint'}</Link> : 'None'}</dd>
            <dt>Reported by</dt><dd>{names.of(it.reporterEmpId)}</dd>
          </dl>
        </section>
        <section className="item-history" aria-labelledby="history">
          <h2 id="history">History</h2>
          <ActivityList projectId={projectId} queryKey={['work', projectId, 'activity', itemId]} load={(page) => data(api.GET('/projects/{projectId}/activity/{entityType}/{entityId}', { params: { path: { projectId, entityType: 'WORK_ITEM', entityId: itemId }, query: { page, size: 10 } } }))} />
        </section>
        </div>
        <div>
      {(parentOfSomething || Boolean(children.data?.length)) && (
        <section aria-labelledby="parts">
          <div className="title-row">
            <h2 id="parts">Parts of this item</h2>
            {can('CREATE_WORK_ITEMS') && parentOfSomething && <button type="button" className="button-quiet" onClick={() => setDialog('child')}>Add a part</button>}
          </div>
          <ErrorNote error={children.error} onRetry={() => void children.refetch()} />
          {children.data?.length === 0 && <p className="hint">Nothing belongs to this item yet.</p>}
          <ul className="item-list" aria-label="Parts">{children.data?.map((child) => <ItemRow key={child.id} item={child} />)}</ul>
        </section>
      )}

        <Comments itemId={itemId} />
        </div>
      </div>

      {dialog === 'edit' && <Dialog title={`Edit ${it.itemKey}`} onClose={() => setDialog(null)}><ItemEditor item={it} onClose={() => setDialog(null)} /></Dialog>}
      {dialog === 'child' && <Dialog title={`Add a part to ${it.itemKey}`} onClose={() => setDialog(null)}><ItemEditor parent={it} onClose={() => setDialog(null)} /></Dialog>}
      {dialog === 'assign' && <Assign item={it} onClose={() => setDialog(null)} />}
      {dialog === 'cancel' && (
        <Dialog title={`Cancel ${it.itemKey}?`} onClose={() => setDialog(null)}>
          <ErrorNote error={move.error} />
          <p>It leaves the line and counts as finished without a result. It can be reopened later.</p>
          <div className="actions">
            <button type="button" disabled={move.isPending} onClick={() => move.mutate('CANCELLED')}>Cancel item</button>
            <button type="button" className="button-quiet" onClick={() => setDialog(null)}>Keep it</button>
          </div>
        </Dialog>
      )}
    </>
  )
}

function Assign({ item, onClose }: { item: Item; onClose: () => void }) {
  const { projectId } = useProject()
  const me = useMe().data
  const names = useNames(projectId)
  const assignees = useAssignees(projectId)
  const [empId, setEmpId] = useState(item.assigneeEmpId ?? '')
  const assign = useChange(
    () => data(api.PATCH('/projects/{projectId}/work-items/{itemId}/assignee', { params: { path: { projectId, itemId: item.id! } }, body: { assigneeEmpId: empId || undefined } })),
    onClose,
  )
  const submit = (event: FormEvent) => { event.preventDefault(); assign.mutate(undefined) }
  return (
    <Dialog title={`Assign ${item.itemKey}`} onClose={onClose}>
      <form onSubmit={submit}>
        <ErrorNote error={assign.error} />
        <SelectField label="Assignee" value={empId} onChange={(e) => setEmpId(e.target.value)}>
          <option value="">Nobody</option>
          {item.assigneeEmpId && !assignees.some((a) => a.empId === item.assigneeEmpId) && <option value={item.assigneeEmpId}>{names.withId(item.assigneeEmpId)}</option>}
          {assignees.map((a) => <option key={a.empId} value={a.empId}>{names.withId(a.empId)}{a.empId === me?.empId && ' (you)'}, {a.role}</option>)}
        </SelectField>
        <div className="actions">
          <button type="submit" disabled={assign.isPending || empId === (item.assigneeEmpId ?? '')}>Save</button>
          <button type="button" className="button-quiet" onClick={onClose}>Cancel</button>
        </div>
      </form>
    </Dialog>
  )
}
