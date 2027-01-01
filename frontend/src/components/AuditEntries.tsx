import { useState } from 'react'
import { useInfiniteQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { api, data } from '../api/client'
import type { components } from '../api/schema'
import { placeKey, type Place } from '../pages/people/useDepartments'
import { namesFrom, personName } from '../work/names'
import { parseTime, startOfDay, timeAgo } from '../work/time'
import { EntryText } from './ActivityList'
import { ErrorNote, Field, Loading, SelectField } from './ui'

export type AuditEntry = components['schemas']['AuditEntryDTO']
type Kind = components['schemas']['EntityType']

const KINDS: Record<Kind, string> = { PROJECT: 'Project', PROJECT_MEMBER: 'Members', WORK_ITEM: 'Work items', SPRINT: 'Sprints' }

export function AuditRow({ audit, withProject }: { audit: AuditEntry; withProject: boolean }) {
  const entry = audit.entry ?? {}
  const people = audit.people ?? []
  const actor = personName(people.find((p) => p.empId === entry.actorEmpId) ?? { empId: entry.actorEmpId })
  return (
    <li className="audit-row">
      <span className="avatar" aria-hidden="true">{initials(actor)}</span>
      <div>
        <EntryText entry={entry} names={namesFrom(people)} />
        <p className="audit-meta">
          {withProject && <><Link to={`/projects/${entry.projectId}/history`}>{audit.projectName}</Link> </>}
          {entry.entityType === 'WORK_ITEM' && <><Link to={`/projects/${entry.projectId}/work-items/${entry.entityId}`}>Open item</Link> </>}
          {entry.timestamp && <time dateTime={parseTime(entry.timestamp).toISOString()}>{timeAgo(entry.timestamp)}</time>}
        </p>
      </div>
    </li>
  )
}

export function initials(name: string): string {
  if (/^EM\d+$/.test(name)) return '#'
  return name.split(/\s+/).filter(Boolean).slice(0, 2).map((part) => part.charAt(0).toUpperCase()).join('')
}

/** The audit log of one project, or of every project the person can open. */
export function AuditEntries({ projectId, places = [], department = '' }: { projectId?: number; places?: Place[]; department?: string }) {
  const [filter, setFilter] = useState({ q: '', department, kind: '', from: '', to: '' })
  const [workspace, deptId] = filter.department.split(':')
  const bind = (name: keyof typeof filter) => ({ value: filter[name], onChange: (e: { target: { value: string } }) => setFilter((old) => ({ ...old, [name]: e.target.value })) })
  const log = useInfiniteQuery({
    queryKey: ['audit', projectId, filter],
    queryFn: ({ pageParam }) => data(api.GET('/audit-log', { params: { query: {
      projectId, workspaceId: Number(workspace) || undefined, deptId, q: filter.q.trim() || undefined, entityType: (filter.kind || undefined) as Kind | undefined,
      from: filter.from ? startOfDay(filter.from) : undefined, before: filter.to ? startOfDay(filter.to, 1) : undefined, page: pageParam, size: 20,
    } } })),
    initialPageParam: 0,
    getNextPageParam: (page) => (page.last === false ? (page.number ?? 0) + 1 : undefined),
  })
  // An entry written between two requests moves the others to the next page, so the same one can arrive twice
  const entries = [...new Map(log.data?.pages.flatMap((p) => p.content ?? []).map((e) => [e.entry?.id, e])).values()]
  const filtered = Object.values(filter).some(Boolean)
  return (
    <>
      <form className="filters" onSubmit={(e) => e.preventDefault()}>
        {!projectId && <Field label="Project" type="search" placeholder="Name or key" {...bind('q')} />}
        {places.length > 1 && (
          <SelectField label="Department" {...bind('department')}>
            <option value="">All</option>
            {places.map((p) => <option key={placeKey(p)} value={placeKey(p)}>{p.deptName}, {p.workspaceName}</option>)}
          </SelectField>
        )}
        <SelectField label="What changed" {...bind('kind')}>
          <option value="">Everything</option>
          {Object.entries(KINDS).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
        </SelectField>
        <Field label="From" type="date" max={filter.to || undefined} {...bind('from')} />
        <Field label="To" type="date" min={filter.from || undefined} {...bind('to')} />
      </form>
      <ErrorNote error={log.error} onRetry={() => void log.refetch()} />
      {log.isPending && <Loading />}
      {log.data && entries.length === 0 && (filtered
        ? <p className="empty-state"><strong>No entry matches these filters</strong>Choose a longer period or another kind of change.</p>
        : <NoEntries />)}
      <ol className="audit" aria-label="History">{entries.map((e) => <AuditRow key={e.entry?.id} audit={e} withProject={!projectId} />)}</ol>
      {log.hasNextPage && <button type="button" className="button-quiet" disabled={log.isFetchingNextPage} onClick={() => void log.fetchNextPage()}>Show older</button>}
    </>
  )
}

export function NoEntries() {
  return <p className="empty-state"><strong>No project activity recorded yet</strong>Changes to projects, members, sprints and work items appear here as soon as they happen.</p>
}
