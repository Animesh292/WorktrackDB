import { useState, type FormEvent } from 'react'
import { useQuery } from '@tanstack/react-query'
import { useSearchParams } from 'react-router'
import { api, data } from '../../api/client'
import { useMe } from '../../auth/useMe'
import { ItemRow } from '../../components/ItemRow'
import { Dialog, ErrorNote, Field, Loading, Pager, SelectField, usePage } from '../../components/ui'
import { PRIORITY_LABEL, TYPE_LABEL, useAssignees, type ItemType, type Priority } from '../../work/item'
import { useNames } from '../../work/names'
import { useProject } from '../../work/project'
import { STATUS_LABEL, type WorkStatus } from '../../work/status'
import { ItemEditor } from './ItemEditor'

const SORTS = { 'updatedAt,desc': 'Last changed', 'itemNumber,desc': 'Newest', 'dueDate,asc': 'Due date', 'title,asc': 'Title' }

/** A value from the address is used only if it is one the API knows. */
const known = <T extends string>(value: string | null, labels: Record<T, string>) => (value && value in labels ? (value as T) : undefined)

export function WorkItems() {
  const { projectId, can } = useProject()
  const me = useMe().data
  const [params, setParams] = useSearchParams()
  const page = usePage()
  const [creating, setCreating] = useState(false)
  const [search, setSearch] = useState(params.get('q') ?? '')
  const names = useNames(projectId)
  const assignees = useAssignees(projectId)
  const assignee = params.get('assignee') ?? ''
  const query = {
    q: params.get('q') || undefined,
    status: known<WorkStatus>(params.get('status'), STATUS_LABEL),
    type: known<ItemType>(params.get('type'), TYPE_LABEL),
    priority: known<Priority>(params.get('priority'), PRIORITY_LABEL),
    overdue: params.get('overdue') === 'true' || undefined,
    unassigned: assignee === 'none' || undefined,
    assigneeEmpId: assignee && assignee !== 'none' ? assignee : undefined,
    sort: known(params.get('sort'), SORTS) ?? 'updatedAt,desc',
    page,
    size: 20,
  }
  const items = useQuery({
    queryKey: ['work', projectId, query],
    queryFn: () => data(api.GET('/projects/{projectId}/work-items', { params: { path: { projectId }, query } })),
  })
  const filtered = ['q', 'status', 'type', 'priority', 'overdue', 'assignee'].some((name) => params.get(name))

  function choose(name: string, value: string) {
    const next = new URLSearchParams(params)
    if (value) next.set(name, value)
    else next.delete(name)
    next.delete('page')
    setParams(next)
  }
  const filter = (name: string, label: string, labels: Record<string, string>) => (
    <SelectField label={label} value={params.get(name) ?? ''} onChange={(e) => choose(name, e.target.value)}>
      <option value="">All</option>
      {Object.entries(labels).map(([value, text]) => <option key={value} value={value}>{text}</option>)}
    </SelectField>
  )
  function submit(event: FormEvent) {
    event.preventDefault()
    choose('q', search.trim())
  }

  return (
    <section aria-labelledby="work">
      <div className="title-row">
        <h2 id="work">Work items</h2>
        {can('CREATE_WORK_ITEMS') && <button type="button" onClick={() => setCreating(true)}>New item</button>}
      </div>
      <form role="search" className="filters" onSubmit={submit}>
        <Field label="Search" type="search" placeholder="Title, key or description" value={search} onChange={(e) => { setSearch(e.target.value); if (!e.target.value) choose('q', '') }} />
        {filter('status', 'Status', STATUS_LABEL)}
        {filter('type', 'Type', TYPE_LABEL)}
        {filter('priority', 'Priority', PRIORITY_LABEL)}
        <SelectField label="Assignee" value={assignee} onChange={(e) => choose('assignee', e.target.value)}>
          <option value="">Everyone</option>
          <option value="none">Unassigned</option>
          {assignees.map((a) => <option key={a.empId} value={a.empId}>{names.withId(a.empId)}{a.empId === me?.empId && ' (you)'}</option>)}
        </SelectField>
        <SelectField label="Due" value={params.get('overdue') ?? ''} onChange={(e) => choose('overdue', e.target.value)}>
          <option value="">Any time</option>
          <option value="true">Overdue</option>
        </SelectField>
        <SelectField label="Sort by" value={query.sort} onChange={(e) => choose('sort', e.target.value)}>
          {Object.entries(SORTS).map(([value, text]) => <option key={value} value={value}>{text}</option>)}
        </SelectField>
      </form>
      <ErrorNote error={items.error} onRetry={() => void items.refetch()} />
      {items.isPending && <Loading />}
      {items.data && <p className="hint" role="status">{items.data.totalElements === 1 ? '1 item' : `${items.data.totalElements} items`}{filtered && ' match'}</p>}
      {items.data?.totalElements === 0 && !filtered && <p>Nothing is planned yet.{can('CREATE_WORK_ITEMS') && ' Create the first item.'}</p>}
      <ul className="item-list" aria-label="Work items">{items.data?.content?.map((item) => <ItemRow key={item.id} item={item} />)}</ul>
      {items.data && <Pager data={items.data} />}
      {creating && <Dialog title="New item" onClose={() => setCreating(false)}><ItemEditor onClose={() => setCreating(false)} /></Dialog>}
    </section>
  )
}
