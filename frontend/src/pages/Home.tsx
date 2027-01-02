import { lazy, Suspense, useState, type ReactNode } from 'react'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { ArrowUpRight } from 'lucide-react'
import { Link, useSearchParams } from 'react-router'
import { api, data } from '../api/client'
import type { components } from '../api/schema'
import { displayName, useMe, type Me } from '../auth/useMe'
import { AuditRow, NoEntries } from '../components/AuditEntries'
import { CountUp } from '../components/CountUp'
import { Hero } from '../components/Hero'
import { ProjectRows } from '../components/ProjectRows'
import { Track } from '../components/Track'
import { Dialog, ErrorNote, Loading } from '../components/ui'
import { longDate } from '../work/dates'
import { HEALTH, HEALTHS, NEEDS_ATTENTION, percent } from '../work/health'
import { personName } from '../work/names'
import { headline, movement, workLine } from '../work/status'
import { useDepartments, type Place } from './people/useDepartments'
import { NewProject } from './project/NewProject'
import { QUEUE, QueueList, queueQuery, QUEUES, type Queue, type Scope, type Whose } from './Work'

const FlowChart = lazy(() => import('../components/charts').then((m) => ({ default: m.FlowChart })))
const HealthRing = lazy(() => import('../components/charts').then((m) => ({ default: m.HealthRing })))

type Summary = components['schemas']['PortfolioSummaryDTO']

/** Every "View all" keeps the chosen department. */
const query = (scope: Scope, more: Record<string, string | string[]> = {}) => {
  const params = new URLSearchParams(scope.deptId ? { department: `${scope.workspaceId}:${scope.deptId}` } : {})
  for (const [name, value] of Object.entries(more)) for (const v of [value].flat()) params.append(name, v)
  const text = params.toString()
  return text ? `?${text}` : ''
}

function useSummary(scope: Scope) {
  return useQuery({ queryKey: ['dashboard', 'summary', scope], queryFn: () => data(api.GET('/portfolio/summary', { params: { query: scope } })), placeholderData: keepPreviousData })
}

export function Home() {
  const me = useMe().data
  if (!me) return null
  if (me.role === 'Admin' && !me.departments?.length) return <Hero place={displayName(me)} title="You are not in a department yet"><p>Ask your administrator to add you to one.</p></Hero>
  return me.role === 'Staff' ? <StaffHome me={me} /> : <LeaderHome me={me} />
}

function greeting(me: Me) {
  const hour = new Date().getHours()
  return `Good ${hour < 12 ? 'morning' : hour < 17 ? 'afternoon' : 'evening'}, ${me.firstName?.trim() || displayName(me)}`
}

// ── Admin and Super-Admin ─────────────────────────────────────────────────────

function LeaderHome({ me }: { me: Me }) {
  const { places, everywhere } = useDepartments()
  const [params, setParams] = useSearchParams()
  const [creating, setCreating] = useState(false)
  const chosen = places.find((p) => `${p.workspaceId}:${p.deptId}` === params.get('department')) ?? (places.length === 1 && !everywhere ? places[0] : undefined)
  const scope: Scope = chosen ? { workspaceId: chosen.workspaceId, deptId: chosen.deptId } : {}
  const summary = useSummary(scope)
  const s = summary.data
  const attention = NEEDS_ATTENTION.reduce((n, h) => n + (s?.projectsByHealth?.[h] ?? 0), 0)
  const active = s?.projectsByStatus?.ACTIVE ?? 0
  const title = !s ? (summary.error ? 'The figures could not be loaded' : 'Loading your dashboard…')
    : attention ? `${attention} ${attention === 1 ? 'project needs' : 'projects need'} attention`
      : active ? 'Every running project is on track' : 'No project is running yet'
  const items = s?.workItemsByStatus ?? {}
  const total = Object.entries(items).reduce((n, [status, count]) => n + (status === 'CANCELLED' ? 0 : count), 0)
  const weeks = s?.weeks ?? []
  const thisWeek = weeks.at(-1)?.completed ?? 0
  const lastWeek = weeks.at(-2)?.completed ?? 0

  return (
    <div className="dashboard">
      <Hero place={`${greeting(me)}. ${chosen ? `${chosen.deptName}, ${chosen.workspaceName}` : everywhere ? 'Whole organisation' : 'All your departments'}`} title={title}>
        <ErrorNote error={summary.error} onRetry={() => void summary.refetch()} />
        <div className="hero-tools">
          {places.length > 1 && (
            <label>
              <span className="sr-only">Department</span>
              <select value={chosen ? `${chosen.workspaceId}:${chosen.deptId}` : ''} onChange={(e) => setParams(e.target.value ? { department: e.target.value } : {})}>
                <option value="">{everywhere ? 'Whole organisation' : 'All your departments'}</option>
                {places.map((p) => <option key={`${p.workspaceId}:${p.deptId}`} value={`${p.workspaceId}:${p.deptId}`}>{p.deptName}, {p.workspaceName}</option>)}
              </select>
            </label>
          )}
          <button type="button" className="button-light" onClick={() => setCreating(true)}>New project</button>
        </div>
        {s && total > 0 && <Track label="Work items by status" {...workLine(items)} />}
      </Hero>
      <div className="wide board">
        <div className="kpis">
          <Kpi name="Running projects" value={s && active} note={s && `${s.projectsByStatus?.DRAFT ?? 0} in draft, ${s.projectsByStatus?.COMPLETED ?? 0} completed`} to={`/projects${query(scope, { status: 'ACTIVE' })}`} graph={<Shares parts={HEALTHS.map((h) => [s?.projectsByHealth?.[h], HEALTH[h].color])} />} />
          <Kpi name="Need attention" value={s && attention} alarm={attention > 0} note={s && `${s.projectsByHealth?.LATE ?? 0} late, ${s.projectsByHealth?.BEHIND ?? 0} behind plan`} to={`/projects${query(scope, { health: NEEDS_ATTENTION })}`} graph={<Shares parts={NEEDS_ATTENTION.map((h) => [s?.projectsByHealth?.[h], HEALTH[h].color])} />} />
          <Kpi name="Work finished" value={s && percent(items.COMPLETED, total)} suffix="%" note={s && `${items.COMPLETED ?? 0} of ${total} items`} graph={<Bar percent={percent(items.COMPLETED, total)} />} />
          <Kpi name="Blocked or overdue" value={s && (items.BLOCKED ?? 0) + (s.overdueItems ?? 0)} alarm={Boolean(items.BLOCKED || s?.overdueItems)} note={s && `${items.BLOCKED ?? 0} blocked, ${s.overdueItems ?? 0} overdue`} to="#work" graph={<Shares parts={[[items.BLOCKED, BLOCKED], [s?.overdueItems, OVERDUE]]} />} />
          <Kpi name="Finished this week" value={s && thisWeek} note={s && `${lastWeek} last week`} graph={<Spark values={weeks.map((w) => w.completed ?? 0)} />} />
        </div>
        <ProjectsPanel scope={scope} attention={attention} ready={Boolean(s)} />
        <HealthPanel summary={s} scope={scope} />
        <FlowPanel summary={s} failed={summary.isError} />
        {chosen || !everywhere ? <PeoplePanel places={chosen ? [chosen] : places} /> : <DepartmentsPanel />}
        <WorkPanel scope={scope} work="ALL" />
        <AuditPanel scope={scope} title="Audit log" more={`/audit-log${query(scope)}`} />
      </div>
      {creating && <Dialog wide title="New project" onClose={() => setCreating(false)}><NewProject onClose={() => setCreating(false)} /></Dialog>}
    </div>
  )
}

// ── Staff ─────────────────────────────────────────────────────────────────────

function StaffHome({ me }: { me: Me }) {
  const board = useQuery({ queryKey: ['dashboard', 'staff'], queryFn: () => data(api.GET('/dashboards/staff')) })
  const summary = useSummary({})
  const b = board.data
  const s = summary.data
  const mine = b?.myItemsByStatus ?? {}
  const open = ['BACKLOG', 'READY', 'IN_PROGRESS', 'IN_REVIEW', 'BLOCKED'].reduce((n, status) => n + (mine[status] ?? 0), 0)
  const attention = NEEDS_ATTENTION.reduce((n, h) => n + (s?.projectsByHealth?.[h] ?? 0), 0)
  const total = open + (mine.COMPLETED ?? 0)
  const title = b ? headline(b.myBlockedItemsCount ?? 0, b.myOverdueItemsCount ?? 0, movement(mine.IN_PROGRESS ?? 0)) : board.error ? 'Your work could not be loaded' : 'Loading your work…'
  return (
    <div className="dashboard">
      <Hero place={`${greeting(me)}. ${me.departments?.map((d) => d.deptName).join(', ') ?? ''}`} title={title}>
        <ErrorNote error={board.error ?? summary.error} onRetry={() => void Promise.all([board.refetch(), summary.refetch()])} />
        {b && <Track label="Your work items by status" {...workLine(mine)} />}
      </Hero>
      <div className="wide board">
        <div className="kpis">
          <Kpi name="Your open work" value={b && open} note={b && `${mine.IN_PROGRESS ?? 0} in progress`} to="#work" graph={<Shares parts={[[mine.BACKLOG, '#8c9ca2'], [mine.READY, '#46a3e0'], [mine.IN_PROGRESS, '#f0a81c'], [mine.IN_REVIEW, '#9d7fe6'], [mine.BLOCKED, BLOCKED]]} />} />
          <Kpi name="Blocked or overdue" value={b && (b.myBlockedItemsCount ?? 0) + (b.myOverdueItemsCount ?? 0)} alarm={Boolean(b?.myBlockedItemsCount || b?.myOverdueItemsCount)} note={b && `${b.myBlockedItemsCount ?? 0} blocked, ${b.myOverdueItemsCount ?? 0} overdue`} to="#work" graph={<Shares parts={[[b?.myBlockedItemsCount, BLOCKED], [b?.myOverdueItemsCount, OVERDUE]]} />} />
          <Kpi name="In the current sprint" value={b && (b.myActiveSprintItemsCount ?? 0)} note={b && 'Assigned to you'} graph={<Bar percent={percent(b?.myActiveSprintItemsCount, open)} />} />
          <Kpi name="Waiting for your review" value={b && (b.myPendingReviewsCount ?? 0)} note={b && `${b.myReportedItemsCount ?? 0} reported by you`} graph={<Bar percent={percent(b?.myPendingReviewsCount, b?.myReportedItemsCount)} />} />
          <Kpi name="You finished" value={b && percent(mine.COMPLETED, total)} suffix="%" note={b && `${mine.COMPLETED ?? 0} of ${total} items`} graph={<Bar percent={percent(mine.COMPLETED, total)} />} />
        </div>
        <WorkPanel scope={{}} work="ASSIGNED" />
        <AuditPanel scope={{}} title="Latest in your projects" more={null} />
        <ProjectsPanel scope={{}} attention={attention} ready={Boolean(s)} />
        <HealthPanel summary={s} scope={{}} />
        <FlowPanel summary={s} failed={summary.isError} full />
      </div>
    </div>
  )
}

// ── Parts ─────────────────────────────────────────────────────────────────────

const Bar = ({ percent: width }: { percent: number }) => <span className="bar"><i style={{ width: `${Math.min(100, width)}%` }} /></span>
const [BLOCKED, OVERDUE] = ['#ea583e', '#f0a81c']

/** A figure that is not loaded is unknown, which is not the same as 0. */
const Figure = ({ value, suffix }: { value?: number; suffix?: string }) =>
  value === undefined ? <><span aria-hidden="true">–</span><span className="sr-only">Not loaded</span></> : <CountUp value={value} suffix={suffix} />

/** Parts of a whole as one line in their colours. The figures beside it say the same. */
const Shares = ({ parts }: { parts: [number | undefined, string][] }) => <span className="shares">{parts.filter(([n]) => n).map(([n, color]) => <i key={color} style={{ flexGrow: n, background: color }} />)}</span>

/** One bar per week, the last one is this week. */
function Spark({ values }: { values: number[] }) {
  const max = Math.max(1, ...values)
  return <span className="spark">{values.map((v, i) => <i key={i} style={{ height: `${(v / max) * 100}%`, animationDelay: `${i * 30}ms` }} />)}</span>
}

function Kpi({ name, value, suffix, note, to, alarm, graph }: { name: string; value?: number; suffix?: string; note?: string; to?: string; alarm?: boolean; graph: ReactNode }) {
  const body = (
    <>
      <span className="kpi-name">{name}{to && <ArrowUpRight className="icon" aria-hidden="true" />}</span>
      <span className="kpi-value"><Figure value={value} suffix={suffix} /></span>
      <span className="kpi-graph" aria-hidden="true">{graph}</span>
      <span className="kpi-note">{note ?? '\u00a0'}</span>
    </>
  )
  const className = `kpi${alarm ? ' kpi-alarm' : ''}`
  if (!to) return <div className={className}>{body}</div>
  return to.startsWith('#') ? <a className={className} href={to}>{body}</a> : <Link className={className} to={to}>{body}</Link>
}

function Panel({ title, size, tools, id, children }: { title: string; size: 'main' | 'side' | 'half' | 'full'; tools?: ReactNode; id?: string; children: ReactNode }) {
  return (
    <section className={`panel panel-${size}`} aria-label={title} id={id}>
      <header><h2>{title}</h2>{tools}</header>
      {children}
    </section>
  )
}

/** Buttons that choose what one panel shows. */
function Tabs<T extends string>({ label, options, value, onChange }: { label: string; options: [T, string, number?][]; value: T; onChange: (value: T) => void }) {
  return (
    <div className="chips" role="group" aria-label={label}>
      {options.map(([key, text, count]) => (
        <button key={key} type="button" aria-pressed={key === value} onClick={() => onChange(key)}>{text}{count !== undefined && <span>{count}</span>}</button>
      ))}
    </div>
  )
}

const ROWS = 5
type View = 'attention' | 'due' | 'all'
const VIEWS = {
  attention: { health: NEEDS_ATTENTION, inUse: true, order: 'ATTENTION' },
  due: { inUse: true, dueWithinDays: 30, order: 'DEADLINE' },
  all: { inUse: true, order: 'ATTENTION' },
} as const
const NONE: Record<View, string> = {
  attention: 'No running project is late, behind plan or holds stuck work.',
  due: 'No project is due in the next 30 days.',
  all: 'There is no project here yet.',
}

function ProjectsPanel({ scope, attention, ready }: { scope: Scope; attention: number; ready: boolean }) {
  const [picked, setPicked] = useState<View | null>(null)
  const view = picked ?? (ready && attention === 0 ? 'all' : 'attention')
  const load = (v: View) => ({ queryKey: ['dashboard', 'projects', scope, v], queryFn: () => data(api.GET('/portfolio/projects', { params: { query: { ...scope, ...VIEWS[v], health: v === 'attention' ? NEEDS_ATTENTION : undefined, size: ROWS } } })) })
  const pages = { attention: useQuery(load('attention')), due: useQuery(load('due')), all: useQuery(load('all')) }
  const page = pages[view]
  const more: Record<string, string | string[]> = view === 'attention' ? { health: NEEDS_ATTENTION } : view === 'due' ? { due: '30' } : { inUse: 'true' }
  const rows = page.data?.content ?? []
  const count = (v: View) => pages[v].data?.totalElements
  return (
    <Panel title="Projects" size="main" tools={<Tabs label="Which projects" value={view} onChange={setPicked} options={[['attention', 'Need attention', count('attention')], ['due', 'Due soon', count('due')], ['all', 'All in use', count('all')]]} />}>
      <div className="panel-body">
        <ErrorNote error={page.error} onRetry={() => void page.refetch()} />
        {page.isPending && <Loading />}
        {page.data && rows.length === 0 && <p className="empty-state"><strong>{view === 'attention' ? 'All clear' : 'Nothing here'}</strong>{NONE[view]}</p>}
        <ProjectRows projects={rows} label="Projects" />
      </div>
      <Link className="view-all" to={`/projects${query(scope, more)}`}>{page.data?.totalElements === 1 ? 'View 1 project' : `View all ${page.data?.totalElements ?? ''} projects`}</Link>
    </Panel>
  )
}

function HealthPanel({ summary, scope }: { summary?: Summary; scope: Scope }) {
  const counts = summary?.projectsByHealth ?? {}
  const total = HEALTHS.reduce((n, h) => n + (counts[h] ?? 0), 0)
  return (
    <Panel title="Project health" size="side">
      <div className="ring">
        {total > 0 && <Suspense fallback={null}><HealthRing counts={counts} /></Suspense>}
        <p><strong><Figure value={summary && total} /></strong>running</p>
      </div>
      <ul className="legend">
        {HEALTHS.map((h) => (
          <li key={h}><Link to={`/projects${query(scope, { health: h })}`} title={HEALTH[h].meaning}><i className="health-dot" style={{ background: HEALTH[h].color }} />{HEALTH[h].label}<strong>{summary ? counts[h] ?? 0 : <Figure />}</strong></Link></li>
        ))}
      </ul>
      <details className="chart-table">
        <summary>What do these mean?</summary>
        <dl className="meanings">{HEALTHS.map((h) => <div key={h}><dt>{HEALTH[h].label}</dt><dd>{HEALTH[h].meaning}</dd></div>)}</dl>
      </details>
    </Panel>
  )
}

function FlowPanel({ summary, failed, full }: { summary?: Summary; failed: boolean; full?: boolean }) {
  const weeks = summary?.weeks ?? []
  const any = weeks.some((w) => w.created || w.completed)
  return (
    <Panel title="Work added and finished" size={full ? 'full' : 'main'} tools={<p className="series"><span><i className="series-finished" />Finished</span><span><i className="series-added" />Added</span></p>}>
      <div className="panel-body flow">
        {!summary && <p className="empty-state">{failed ? 'The figures could not be loaded.' : 'Loading…'}</p>}
        {summary && !any && <p className="empty-state"><strong>No work in the last 12 weeks</strong>The chart fills as work items are added and finished.</p>}
        {any && <Suspense fallback={<Loading />}><div aria-hidden="true"><FlowChart weeks={weeks} /></div></Suspense>}
        {any && (
          <details className="chart-table">
            <summary>Show the 12 weeks as a table</summary>
            <table><thead><tr><th>Week of</th><th className="num">Added</th><th className="num">Finished</th></tr></thead>
              <tbody>{weeks.map((w) => <tr key={w.weekStart}><th scope="row">{longDate(w.weekStart!)}</th><td className="num">{w.created}</td><td className="num">{w.completed}</td></tr>)}</tbody></table>
          </details>
        )}
      </div>
    </Panel>
  )
}

function Bars({ rows, unit }: { rows: { key: string; name: string; value: number; stuck: number; to?: string }[]; unit: string }) {
  const max = Math.max(1, ...rows.map((r) => r.value))
  return (
    <ul className="bars">
      {rows.map((r) => (
        <li key={r.key}>
          <p>{r.to ? <Link to={r.to}>{r.name}</Link> : <span>{r.name}</span>}<strong>{r.value} {unit === 'projects' && r.value === 1 ? 'project' : unit}</strong></p>
          <span className="bar" aria-hidden="true"><i style={{ width: `${(r.value / max) * 100}%` }} /></span>
          <small className={r.stuck ? 'alarm' : ''}>{r.stuck ? `${r.stuck} blocked or overdue` : 'Nothing stuck'}</small>
        </li>
      ))}
    </ul>
  )
}

const BARS = 4

function DepartmentsPanel() {
  const departments = useQuery({ queryKey: ['dashboard', 'organisation', 'departments'], queryFn: () => data(api.GET('/dashboards/super-admin/departments', { params: { query: { size: 100 } } })) })
  const rows = (departments.data?.content ?? []).map((d) => ({
    key: `${d.workspaceId}:${d.deptId}`, name: `${d.deptName}, ${d.workspaceName}`, value: d.openProjects ?? 0, stuck: (d.blockedItems ?? 0) + (d.overdueItems ?? 0), to: `/?department=${d.workspaceId}:${d.deptId}`,
  })).sort((a, b) => b.value - a.value || b.stuck - a.stuck).slice(0, BARS)
  return (
    <Panel title="Busiest departments" size="side">
      <div className="panel-body">
        <ErrorNote error={departments.error} onRetry={() => void departments.refetch()} />
        {departments.isPending && <Loading />}
        <Bars rows={rows} unit="projects" />
      </div>
      <Link className="view-all" to="/departments">View all {departments.data?.totalElements ?? ''} departments</Link>
    </Panel>
  )
}

function PeoplePanel({ places }: { places: Place[] }) {
  const people = useQuery({
    queryKey: ['dashboard', 'people', places.map((p) => `${p.workspaceId}:${p.deptId}`)],
    queryFn: async () => (await Promise.all(places.map((p) => data(api.GET('/dashboards/department/{workspaceId}/{deptId}/employees', { params: { path: { workspaceId: p.workspaceId, deptId: p.deptId }, query: { size: 100 } } }))))).flatMap((page) => page.content ?? []),
  })
  const busiest = [...(people.data ?? [])].sort((a, b) => (b.openItems ?? 0) - (a.openItems ?? 0)).slice(0, BARS)
  return (
    <Panel title="Open work by person" size="side">
      <div className="panel-body">
        <ErrorNote error={people.error} onRetry={() => void people.refetch()} />
        {people.isPending && <Loading />}
        <Bars unit="open" rows={busiest.map((e) => ({ key: e.empId ?? '', name: personName(e), value: e.openItems ?? 0, stuck: (e.blockedItems ?? 0) + (e.overdueItems ?? 0) }))} />
      </div>
      <Link className="view-all" to="/people/employees">View all people</Link>
    </Panel>
  )
}

function WorkPanel({ scope, work }: { scope: Scope; work: Whose }) {
  const [picked, setPicked] = useState<Queue | null>(null)
  const pages = { BLOCKED: useQuery(queueQuery('BLOCKED', scope, work, 0, ROWS)), OVERDUE: useQuery(queueQuery('OVERDUE', scope, work, 0, ROWS)), REVIEW: useQuery(queueQuery('REVIEW', scope, work, 0, ROWS)), MOVING: useQuery(queueQuery('MOVING', scope, work, 0, ROWS)) }
  // Without a choice, the first list that has something in it
  const queue = picked ?? QUEUES.find((q) => pages[q].data?.totalElements) ?? 'BLOCKED'
  const page = pages[queue]
  return (
    <Panel title={work === 'ASSIGNED' ? 'Your work' : 'Work that needs a push'} size="half" id="work" tools={<Tabs label="Which work" value={queue} onChange={setPicked} options={QUEUES.map((q) => [q, QUEUE[q].label, pages[q].data?.totalElements])} />}>
      <div className="panel-body"><QueueList queue={queue} page={page} /></div>
      {Boolean(page.data?.totalElements) && <Link className="view-all" to={`/work${query(scope, { queue })}`}>{page.data?.totalElements === 1 ? 'View 1 item' : `View all ${page.data?.totalElements} items`}</Link>}
    </Panel>
  )
}

function AuditPanel({ scope, title, more }: { scope: Scope; title: string; more: string | null }) {
  const log = useQuery({ queryKey: ['audit', 'summary', scope], queryFn: () => data(api.GET('/audit-log', { params: { query: { ...scope, size: 4 } } })) })
  const entries = log.data?.content ?? []
  return (
    <Panel title={title} size="half">
      <div className="panel-body">
        <ErrorNote error={log.error} onRetry={() => void log.refetch()} />
        {log.isPending && <Loading />}
        {log.data && entries.length === 0 && <NoEntries />}
        <ol className="audit" aria-label={title}>{entries.map((e) => <AuditRow key={e.entry?.id} audit={e} withProject />)}</ol>
      </div>
      {more && <Link className="view-all" to={more}>View the full audit log</Link>}
    </Panel>
  )
}
