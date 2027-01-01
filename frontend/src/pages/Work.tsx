import { keepPreviousData, queryOptions, useQuery } from '@tanstack/react-query'
import { Link, useSearchParams } from 'react-router'
import { api, data } from '../api/client'
import type { components } from '../api/schema'
import { useMe } from '../auth/useMe'
import { ErrorNote, Loading, Pager, SelectField, usePage } from '../components/ui'
import { shortDate } from '../work/dates'
import { STATUS_LABEL } from '../work/status'
import { placeKey, useDepartments } from './people/useDepartments'

export type Scope = { workspaceId?: number; deptId?: string }
export type Queue = 'BLOCKED' | 'OVERDUE' | 'REVIEW' | 'MOVING'
/** Staff see what is assigned to them, Admins and Super-Admins all work in their projects. */
export type Whose = 'ALL' | 'ASSIGNED'
export const QUEUES: Queue[] = ['BLOCKED', 'OVERDUE', 'REVIEW', 'MOVING']
export const QUEUE: Record<Queue, { label: string; none: string }> = {
  BLOCKED: { label: 'Blocked', none: 'Nothing is blocked.' },
  OVERDUE: { label: 'Overdue', none: 'Nothing is overdue.' },
  REVIEW: { label: 'To review', none: 'Nothing waits for a review.' },
  MOVING: { label: 'In progress', none: 'Nothing is in progress.' },
}
type ItemPage = components['schemas']['PageWorkItemResponseDTO']

export function queueQuery(queue: Queue, scope: Scope, whose: Whose, page: number, size: number) {
  const status = queue === 'MOVING' ? 'IN_PROGRESS' as const : queue === 'REVIEW' ? 'IN_REVIEW' as const : 'BLOCKED' as const
  const filter = { page, size, ...(queue === 'OVERDUE' ? { overdue: true, sort: 'dueDate' } : { status }) }
  return queryOptions({
    queryKey: ['work', 'queue', scope, whose, queue, page, size],
    queryFn: () => data(scope.deptId
      ? api.GET('/dashboards/department/{workspaceId}/{deptId}/work-items', { params: { path: { workspaceId: scope.workspaceId!, deptId: scope.deptId }, query: filter } })
      : api.GET('/dashboards/staff/work-items', { params: { query: { ...filter, scope: queue === 'REVIEW' ? 'REVIEW' : whose } } })),
  })
}

export function QueueList({ queue, page }: { queue: Queue; page: { data?: ItemPage; error: unknown; isPending: boolean; refetch: () => unknown } }) {
  const items = page.data?.content ?? []
  return (
    <>
      <ErrorNote error={page.error} onRetry={() => void page.refetch()} />
      {page.isPending && <Loading />}
      {page.data && items.length === 0 && <p className="empty-state"><strong>All clear</strong>{QUEUE[queue].none}</p>}
      <ul className="items" aria-label={QUEUE[queue].label}>
        {items.map((item) => (
          <li key={item.id}>
            <span className={`dot tone-${item.status?.toLowerCase()}`} aria-hidden="true" />
            <div>
              <strong><Link to={`/projects/${item.projectId}/work-items/${item.id}`}>{item.title}</Link></strong>
              <span>{[item.itemKey, item.status && STATUS_LABEL[item.status], item.dueDate && `due ${shortDate(item.dueDate)}`].filter(Boolean).join(', ')}</span>
            </div>
          </li>
        ))}
      </ul>
    </>
  )
}

export function Work() {
  const leads = useMe().data?.role !== 'Staff'
  const { places } = useDepartments()
  const [params, setParams] = useSearchParams()
  const page = usePage()
  const queue = QUEUES.find((q) => q === params.get('queue')) ?? 'BLOCKED'
  const [workspace, deptId] = (params.get('department') ?? '').split(':')
  const scope: Scope = deptId ? { workspaceId: Number(workspace), deptId } : {}
  const items = useQuery({ ...queueQuery(queue, scope, leads ? 'ALL' : 'ASSIGNED', page, 20), placeholderData: keepPreviousData })
  const choose = (name: string, value: string) => setParams((old) => {
    const next = new URLSearchParams(old)
    if (value) next.set(name, value)
    else next.delete(name)
    next.delete('page')
    return next
  })
  const title = leads ? 'Work' : 'Your work'
  return (
    <div className="wide page">
      <title>{`${title}, WorkTrack`}</title>
      <div className="title-row"><h1>{title}</h1></div>
      <div className="filters">
        <SelectField label="Show" value={queue} onChange={(e) => choose('queue', e.target.value)}>
          {QUEUES.map((q) => <option key={q} value={q}>{QUEUE[q].label}</option>)}
        </SelectField>
        {leads && places.length > 1 && (
          <SelectField label="Department" value={params.get('department') ?? ''} onChange={(e) => choose('department', e.target.value)}>
            <option value="">All</option>
            {places.map((p) => <option key={placeKey(p)} value={placeKey(p)}>{p.deptName}, {p.workspaceName}</option>)}
          </SelectField>
        )}
      </div>
      {items.data && <p className="hint" role="status">{items.data.totalElements === 1 ? '1 item' : `${items.data.totalElements} items`}</p>}
      <QueueList queue={queue} page={items} />
      {items.data && <Pager data={items.data} />}
    </div>
  )
}
