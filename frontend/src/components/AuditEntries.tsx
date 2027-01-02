import { useEffect, useState } from 'react'
import { useInfiniteQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { api, data } from '../api/client'
import type { components } from '../api/schema'
import { useMe } from '../auth/useMe'
import { useWorkspaces } from '../pages/organisation/useWorkspaces'
import { placeKey, type Place } from '../pages/people/useDepartments'
import { changesIn, summary } from '../work/activity'
import { nameAndId, namesFrom, personName } from '../work/names'
import { useChange } from '../work/project'
import { addressText, effectOf } from '../work/rollback'
import { istTime, parseTime, startOfIstDay, timeLeft } from '../work/time'
import { EntryText } from './ActivityList'
import { Dialog, ErrorNote, Field, Loading, SelectField } from './ui'

export type AuditEntry = components['schemas']['AuditEntryDTO']
type Kind = components['schemas']['EntityType']

const KINDS: Record<Kind, string> = {
  PROJECT: 'Projects', PROJECT_MEMBER: 'Members', WORK_ITEM: 'Work items', SPRINT: 'Sprints', WORKSPACE: 'Workspaces', DEPARTMENT: 'Departments', EMPLOYEE: 'Employees', REGISTRATION: 'Applications',
}
const IN_PROJECTS: Kind[] = ['PROJECT', 'PROJECT_MEMBER', 'WORK_ITEM', 'SPRINT']

const Time = ({ value }: { value: string }) => <time dateTime={parseTime(value).toISOString()}>{istTime(value)}</time>

export function AuditRow({ audit, withProject, onRollBack }: { audit: AuditEntry; withProject: boolean; onRollBack?: (audit: AuditEntry) => void }) {
  const leads = useMe().data?.role !== 'Staff'
  const entry = audit.entry ?? {}
  const people = audit.people ?? []
  const person = (empId: string | undefined) => people.find((p) => p.empId === empId) ?? { empId }
  return (
    <li className="audit-row">
      <span className="avatar" aria-hidden="true">{initials(personName(person(entry.actorEmpId)))}</span>
      <div className="audit-what">
        {audit.rollbackOf != null && <span className="pill">Rollback</span>}
        <EntryText entry={entry} names={namesFrom(people)} />
        <p className="audit-meta">
          {entry.timestamp && <Time value={entry.timestamp} />}
          <span>By {nameAndId(person(entry.actorEmpId))}</span>
          {leads && <span>{addressText(audit.ipAddress)}</span>}
          {withProject && entry.projectId != null && <Link to={`/projects/${entry.projectId}/history`}>{audit.projectName}</Link>}
          {entry.projectId == null && audit.deptName && <span>{audit.deptName}</span>}
          {entry.entityType === 'WORK_ITEM' && <Link to={`/projects/${entry.projectId}/work-items/${entry.entityId}`}>Open item</Link>}
        </p>
      </div>
      {onRollBack && leads && <RollbackState audit={audit} by={(empId) => personName(person(empId))} onRollBack={() => onRollBack(audit)} />}
    </li>
  )
}

/** The current time, every second while it is needed. */
function useNow(running: boolean) {
  const [now, setNow] = useState(() => new Date())
  useEffect(() => {
    if (!running) return
    const timer = setInterval(() => setNow(new Date()), 1000)
    return () => clearInterval(timer)
  }, [running])
  return now
}

function RollbackState({ audit, by, onRollBack }: { audit: AuditEntry; by: (empId: string | undefined) => string; onRollBack: () => void }) {
  const { state: loaded, until, doneByEmpId, doneAt } = audit.rollback ?? {}
  const now = useNow(loaded === 'POSSIBLE')
  // The button goes away the moment the time is up, without loading the page again
  const state = loaded === 'POSSIBLE' && parseTime(until!) <= now ? 'LOCKED' : loaded
  return (
    <div className="audit-undo">
      {state === 'POSSIBLE' && <><button type="button" className="button-quiet" onClick={onRollBack}>Roll back<span className="sr-only">: {audit.entry?.description}</span></button><small className="countdown">{timeLeft(until!, now)} left<Hourglass /></small></>}
      {state === 'LOCKED' && <small title={`Locked since ${istTime(until!)}`}><Lock />Locked after 24 hours</small>}
      {state === 'DONE' && <small>Rolled back by {by(doneByEmpId)}, {istTime(doneAt!)}</small>}
      {state === 'NOT_SUPPORTED' && <small>Cannot be rolled back</small>}
      {state === 'NOT_ALLOWED' && <small>{['WORKSPACE', 'DEPARTMENT'].includes(audit.entry?.entityType ?? '') || audit.entry?.action === 'EMPLOYEE_ROLE_CHANGED' ? 'Only a Super-Admin can roll this back' : 'Only an Admin of the department can roll this back'}</small>}
    </div>
  )
}

function Lock() {
  return <svg className="lock" viewBox="0 0 16 16" aria-hidden="true"><rect x="3" y="7" width="10" height="7" rx="1.5" fill="currentColor" /><path d="M5 7V5a3 3 0 0 1 6 0v2" fill="none" stroke="currentColor" strokeWidth="1.6" /></svg>
}

function Hourglass() {
  return <svg className="hourglass" viewBox="0 0 16 16" aria-hidden="true"><path d="M3.5 1.8h9M3.5 14.2h9M4.8 1.8v2.4c0 1.6 3.2 2.5 3.2 3.8S4.8 10.2 4.8 11.8v2.4M11.2 1.8v2.4c0 1.6-3.2 2.5-3.2 3.800s3.2 2.2 3.2 3.8v2.4" fill="none" stroke="currentColor" strokeWidth="1.4" strokeLinecap="round" strokeLinejoin="round" /><path d="M5.8 13.700c0-1.3 1-2 2.2-2.6 1.2.6 2.2 1.3 2.2 2.600z" fill="currentColor" /></svg>
}

function RollBackDialog({ audit, onClose }: { audit: AuditEntry; onClose: () => void }) {
  const entry = audit.entry ?? {}
  const names = namesFrom(audit.people ?? [])
  const run = useChange(() => api.POST('/audit-log/{entryId}/rollback', { params: { path: { entryId: entry.id! } }, parseAs: 'text' }), onClose)
  return (
    <Dialog title="Roll back this action?" onClose={onClose}>
      <ErrorNote error={run.error} />
      <blockquote>{names.inText(summary(entry))}<br />{entry.timestamp && <Time value={entry.timestamp} />}</blockquote>
      <p>{effectOf(entry)}</p>
      {changesIn(entry).map((c) => <p key={c.field} className="change">{c.field}: <del>{names.inText(c.to)}</del> back to <ins>{names.inText(c.from)}</ins></p>)}
      <p className="hint">The rollback is written to the audit log under your name. It is refused if somebody changed the same thing again after this action.</p>
      <div className="actions">
        <button type="button" disabled={run.isPending} onClick={() => run.mutate(undefined)}>{run.isPending ? 'Rolling back…' : 'Roll back'}</button>
        <button type="button" className="button-quiet" onClick={onClose}>Not now</button>
      </div>
    </Dialog>
  )
}

export function initials(name: string): string {
  if (/^EM\d+$/.test(name)) return '#'
  return name.split(/\s+/).filter(Boolean).slice(0, 2).map((part) => part.charAt(0).toUpperCase()).join('')
}

/** The audit log of one project, or of everything the person can open. */
export function AuditEntries({ projectId, places = [], department = '' }: { projectId?: number; places?: Place[]; department?: string }) {
  const role = useMe().data?.role
  const staff = role === 'Staff'
  // A new workspace has no department yet, but its creation is in the log
  const workspaces = useWorkspaces(role === 'Super-Admin' && !projectId).data ?? [...new Map(places.map((p) => [p.workspaceId, p])).values()]
  const [filter, setFilter] = useState({ q: '', department, kind: '', from: '', to: '' })
  const [undoing, setUndoing] = useState<AuditEntry | null>(null)
  const [workspace, deptId] = filter.department.split(':')
  const bind = (name: keyof typeof filter) => ({ value: filter[name], onChange: (e: { target: { value: string } }) => setFilter((old) => ({ ...old, [name]: e.target.value })) })
  const log = useInfiniteQuery({
    queryKey: ['audit', projectId, filter],
    queryFn: ({ pageParam }) => data(api.GET('/audit-log', { params: { query: {
      projectId, workspaceId: Number(workspace) || undefined, deptId, q: filter.q.trim() || undefined, entityType: (filter.kind || undefined) as Kind | undefined,
      from: filter.from ? startOfIstDay(filter.from) : undefined, before: filter.to ? startOfIstDay(filter.to, 1) : undefined, page: pageParam, size: 20,
    } } })),
    initialPageParam: 0,
    getNextPageParam: (page) => (page.last === false ? (page.number ?? 0) + 1 : undefined),
  })
  // An entry written between two requests moves the others to the next page, so the same one can arrive twice
  const entries = [...new Map(log.data?.pages.flatMap((p) => p.content ?? []).map((e) => [e.entry?.id, e])).values()]
  const filtered = Object.values(filter).some(Boolean)
  const kinds = projectId || staff ? IN_PROJECTS : (Object.keys(KINDS) as Kind[]).filter((kind) => kind !== 'WORKSPACE' || role === 'Super-Admin')
  return (
    <>
      <form className="filters" onSubmit={(e) => e.preventDefault()}>
        {!projectId && <Field label="Project" type="search" placeholder="Name or key" {...bind('q')} />}
        {(places.length > 1 || (!projectId && workspaces.length > 1)) && (
          <SelectField label="Department" {...bind('department')}>
            <option value="">All</option>
            {workspaces.map((w) => (
              <optgroup key={w.workspaceId} label={w.workspaceName ?? ''}>
                <option value={`${w.workspaceId}:`}>All of {w.workspaceName}</option>
                {places.filter((p) => p.workspaceId === w.workspaceId).map((p) => <option key={placeKey(p)} value={placeKey(p)}>{p.deptName}, {p.workspaceName}</option>)}
              </optgroup>
            ))}
          </SelectField>
        )}
        <SelectField label="What changed" {...bind('kind')}>
          <option value="">Everything</option>
          {kinds.map((kind) => <option key={kind} value={kind}>{KINDS[kind]}</option>)}
        </SelectField>
        <Field label="From" type="date" max={filter.to || undefined} {...bind('from')} />
        <Field label="To" type="date" min={filter.from || undefined} {...bind('to')} />
      </form>
      <ErrorNote error={log.error} onRetry={() => void log.refetch()} />
      {log.isPending && <Loading />}
      {log.data && entries.length === 0 && (filtered
        ? <p className="empty-state"><strong>No entry matches these filters</strong>Choose a longer period or another kind of change.</p>
        : <NoEntries />)}
      <ol className="audit" aria-label="History">{entries.map((e) => <AuditRow key={e.entry?.id} audit={e} withProject={!projectId} onRollBack={setUndoing} />)}</ol>
      {log.hasNextPage && <button type="button" className="button-quiet" disabled={log.isFetchingNextPage} onClick={() => void log.fetchNextPage()}>Show older</button>}
      {undoing && <RollBackDialog audit={undoing} onClose={() => setUndoing(null)} />}
    </>
  )
}

export function NoEntries() {
  return <p className="empty-state"><strong>No activity recorded yet</strong>Changes to projects, members, sprints and work items appear here as soon as they happen.</p>
}
