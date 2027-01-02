import { useState } from 'react'
import { keepPreviousData, useQueries } from '@tanstack/react-query'
import { useSearchParams } from 'react-router'
import { api, data } from '../../../api/client'
import { useMe } from '../../../auth/useMe'
import { ErrorNote, SelectField } from '../../../components/ui'
import { useAssigneeFilter } from '../../../work/item'
import { useNames } from '../../../work/names'
import { useProject } from '../../../work/project'
import { STATUS_LABEL, type WorkStatus } from '../../../work/status'
import { nextSteps } from '../../../work/steps'
import { useOpenSprints } from '../ProjectTabs'
import { Lanes, type Draft, type Lane } from './Lanes'
import { ViewRow } from './ViewRow'

const COLUMNS: { status: WorkStatus; meaning: string; empty: string }[] = [
  { status: 'BACKLOG', meaning: 'Ideas and plans', empty: 'No ideas waiting' },
  { status: 'READY', meaning: 'Can start now', empty: 'Nothing is ready to start' },
  { status: 'IN_PROGRESS', meaning: 'Being worked on', empty: 'Nobody works on anything' },
  { status: 'BLOCKED', meaning: 'Waiting', empty: 'Nothing is stuck' },
  { status: 'IN_REVIEW', meaning: 'To be checked', empty: 'Nothing to check' },
  { status: 'COMPLETED', meaning: 'Last finished first', empty: 'Nothing finished yet' },
]
const STEP = 50

/** One column per status. Dropping a card in another column changes its status, by the same rules as on its page. */
export function Board() {
  const { projectId, can } = useProject()
  const me = useMe().data
  const names = useNames(projectId)
  const [params, setParams] = useSearchParams()
  const [sizes, setSizes] = useState<Partial<Record<WorkStatus, number>>>({})
  const assignee = params.get('assignee') ?? ''
  const assignees = useAssigneeFilter(projectId, assignee)
  const sprintId = Number(params.get('sprint')) || undefined
  const filter = { sprintId, unassigned: assignee === 'none' || undefined, assigneeEmpId: assignee && assignee !== 'none' ? assignee : undefined }
  const sprints = useOpenSprints(projectId)
  const columns = useQueries({
    queries: COLUMNS.map(({ status }) => {
      const query = { ...filter, status, size: sizes[status] ?? STEP, sort: status === 'COMPLETED' ? 'updatedAt,desc' : 'boardPosition,itemNumber,asc' }
      return { queryKey: ['work', projectId, 'board', query], queryFn: () => data(api.GET('/projects/{projectId}/work-items', { params: { path: { projectId }, query } })), placeholderData: keepPreviousData }
    }),
  })
  const setStatus = (itemId: number, newStatus: WorkStatus) => data(api.PATCH('/projects/{projectId}/work-items/{itemId}/status', { params: { path: { projectId, itemId } }, body: { newStatus } }))

  /** A new item starts in the backlog. Only who may move every item can put it further ahead, and a new item belongs to nobody. */
  const creates = (status: WorkStatus) => can('CREATE_WORK_ITEMS') && (!sprintId || can('MANAGE_SPRINTS')) && (!filter.assigneeEmpId || can('ASSIGN_WORK_ITEMS'))
    && (status === 'BACKLOG' || ((status === 'READY' || status === 'IN_PROGRESS') && can('UPDATE_ANY_WORK_ITEMS')))
  const create = (status: WorkStatus) => async (draft: Draft) => {
    const item = await data(api.POST('/projects/{projectId}/work-items', { params: { path: { projectId } }, body: { ...draft, sprintId, assigneeEmpId: draft.assigneeEmpId ?? filter.assigneeEmpId } }))
    if (status !== 'BACKLOG') await setStatus(item.id!, status)
  }

  const lanes = COLUMNS.map(({ status, meaning, empty }, i): Lane => {
    const page = columns[i]!.data
    const items = page?.content ?? []
    const total = page?.totalElements ?? 0
    return {
      id: status, title: STATUS_LABEL[status], tone: status.toLowerCase(), items, total, empty, loading: columns[i]!.isPending, arranged: status !== 'COMPLETED',
      head: <><h3>{STATUS_LABEL[status]}</h3><span className="lane-count">{total}</span><p>{meaning}</p></>,
      create: creates(status) ? create(status) : undefined,
      more: total > items.length && items.length > 0 ? () => setSizes((old) => ({ ...old, [status]: (old[status] ?? STEP) + STEP })) : undefined,
    }
  })
  const choose = (name: string, value: string) => setParams((old) => {
    const next = new URLSearchParams(old)
    next.set('view', 'board')
    if (value) next.set(name, value)
    else next.delete(name)
    return next
  })
  const failed = columns.find((c) => c.error)

  return (
    <>
      <ViewRow legend text={can('UPDATE_OWN_WORK_ITEMS') ? 'Drag cards from stage to stage. Most important on top.' : 'Every card in its stage. Most important on top.'}>
        <SelectField label="Assignee" value={assignee} onChange={(e) => choose('assignee', e.target.value)}>
          <option value="">Everyone</option>
          <option value="none">Unassigned</option>
          {assignees.map((a) => <option key={a.empId} value={a.empId}>{names.withId(a.empId)}{a.empId === me?.empId && ' (you)'}</option>)}
        </SelectField>
        <SelectField label="Sprint" value={sprintId ?? ''} onChange={(e) => choose('sprint', e.target.value)}>
          <option value="">All work</option>
          {sprints.data?.map((s) => <option key={s.id} value={s.id}>{s.name}{s.state === 'ACTIVE' && ' (active)'}</option>)}
        </SelectField>
      </ViewRow>
      <ErrorNote error={failed?.error} onRetry={() => columns.forEach((c) => void c.refetch())} />
      <Lanes key={projectId} lanes={lanes} layout="columns" mayEnter={(item, _, to) => nextSteps(item, can, me?.empId).includes(to as WorkStatus)} move={(item, _, to) => setStatus(item.id!, to as WorkStatus)} />
    </>
  )
}
