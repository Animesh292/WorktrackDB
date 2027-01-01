import type { ReactNode } from 'react'
import { useQuery } from '@tanstack/react-query'
import { api, data } from '../api/client'
import type { components } from '../api/schema'
import { displayName, useMe, type Me } from '../auth/useMe'
import { Track } from '../components/Track'
import { ErrorNote, Loading } from '../components/ui'
import { headline, movement, projectLine, STATUS_LABEL, workLine } from '../work/status'

type Item = components['schemas']['WorkItemResponseDTO']
type Department = components['schemas']['MyDepartmentDTO']

export function Home() {
  const me = useMe().data
  if (!me) return null
  if (me.role === 'Super-Admin') return <OrganisationHome me={me} />
  if (me.role === 'Admin') {
    const departments = me.departments ?? []
    return departments.length ? departments.map((d) => <DepartmentHome key={`${d.workspaceId}-${d.deptId}`} department={d} />) : <NoDepartment me={me} />
  }
  return <StaffHome me={me} />
}

function Hero({ place, title, children }: { place: string; title: string; children?: ReactNode }) {
  return (
    <section className="hero">
      <div className="wide">
        <p className="place">{place}</p>
        <h1>{title}</h1>
        {children}
      </div>
    </section>
  )
}

function NoDepartment({ me }: { me: Me }) {
  return <Hero place={displayName(me)} title="You are not in a department yet"><p>Ask your administrator to add you to one.</p></Hero>
}

function StaffHome({ me }: { me: Me }) {
  const board = useQuery({ queryKey: ['dashboard', 'staff'], queryFn: () => data(api.GET('/dashboards/staff')) })
  const list = (query: { status?: 'BLOCKED' | 'IN_PROGRESS'; overdue?: boolean }) =>
    data(api.GET('/dashboards/staff/work-items', { params: { query: { ...query, size: 6 } } }))
  const place = [displayName(me), me.departments?.map((d) => d.deptName).join(', ')].filter(Boolean).join(', ')
  if (!board.data) return <Waiting place={place} query={board} />
  const b = board.data
  return (
    <>
      <Hero place={place} title={headline(b.myBlockedItemsCount ?? 0, b.myOverdueItemsCount ?? 0, movement(b.myItemsByStatus?.IN_PROGRESS ?? 0))}>
        <Track label="Your work items by status" {...workLine(b.myItemsByStatus)} />
      </Hero>
      <Facts facts={[['To review', b.myPendingReviewsCount], ['In the current sprint', b.myActiveSprintItemsCount], ['Your projects', b.myAccessibleProjectsCount], ['Reported by you', b.myReportedItemsCount]]} />
      <WorkLists scope={['staff']} list={list} />
    </>
  )
}

function DepartmentHome({ department }: { department: Department }) {
  const path = { workspaceId: department.workspaceId ?? 0, deptId: department.deptId ?? '' }
  const key = ['department', path.workspaceId, path.deptId]
  const board = useQuery({ queryKey: ['dashboard', ...key], queryFn: () => data(api.GET('/dashboards/department/{workspaceId}/{deptId}', { params: { path } })) })
  const list = (query: { status?: 'BLOCKED' | 'IN_PROGRESS'; overdue?: boolean }) =>
    data(api.GET('/dashboards/department/{workspaceId}/{deptId}/work-items', { params: { path, query: { ...query, size: 6 } } }))
  const place = `${department.deptName}, ${department.workspaceName}`
  if (!board.data) return <Waiting place={place} query={board} />
  const b = board.data
  return (
    <>
      <Hero place={place} title={headline(b.blockedItemsCount ?? 0, b.overdueItemsCount ?? 0, movement(b.workItemsByStatus?.IN_PROGRESS ?? 0))}>
        <Track label={`Work items of ${department.deptName} by status`} {...workLine(b.workItemsByStatus)} />
      </Hero>
      <Facts facts={[['Waiting for review', b.pendingReviewsCount], ['Active sprints', b.activeSprintsCount], ['Projects', b.totalProjects], ['People', b.totalEmployeesInDept]]} />
      <WorkLists scope={key} list={list} />
    </>
  )
}

function OrganisationHome({ me }: { me: Me }) {
  const board = useQuery({ queryKey: ['dashboard', 'organisation'], queryFn: () => data(api.GET('/dashboards/super-admin')) })
  const departments = useQuery({ queryKey: ['dashboard', 'organisation', 'departments'], queryFn: () => data(api.GET('/dashboards/super-admin/departments', { params: { query: { size: 50 } } })) })
  const place = `${displayName(me)}, whole organisation`
  if (!board.data) return <Waiting place={place} query={board} />
  const b = board.data
  return (
    <>
      <Hero place={place} title={headline(b.blockedWorkItemsCount ?? 0, b.overdueWorkItemsCount ?? 0, 'Nothing is blocked or overdue')}>
        <Track label="Projects by status" stations={projectLine(b.projectsByStatus)} />
      </Hero>
      <Facts facts={[['Waiting for review', b.pendingReviewsCount], ['Active sprints', b.activeSprintsCount], ['Departments', b.totalDepartments], ['People', b.totalEmployees]]} />
      <section className="wide" aria-labelledby="departments">
        <h2 id="departments">Departments</h2>
        <ErrorNote error={departments.error} onRetry={() => void departments.refetch()} />
        {departments.isPending && <Loading />}
        {departments.data && (
          <div className="scroll">
            <table>
              <thead><tr><th>Department</th><th>Workspace</th><th className="num">People</th><th className="num">Open projects</th><th className="num">In review</th><th className="num">Blocked</th><th className="num">Overdue</th></tr></thead>
              <tbody>
                {departments.data.content?.map((d) => (
                  <tr key={`${d.workspaceId}-${d.deptId}`}>
                    <th scope="row">{d.deptName}</th><td>{d.workspaceName}</td><td className="num">{d.employees}</td><td className="num">{d.openProjects}</td><td className="num">{d.pendingReviews}</td>
                    <td className={`num ${d.blockedItems ? 'alarm' : ''}`}>{d.blockedItems}</td><td className={`num ${d.overdueItems ? 'alarm' : ''}`}>{d.overdueItems}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        {departments.data && !departments.data.last && <p className="hint">The first 50 of {departments.data.totalElements} departments.</p>}
      </section>
    </>
  )
}

function Waiting({ place, query }: { place: string; query: { error: unknown; refetch: () => unknown } }) {
  return <Hero place={place} title={query.error ? 'Your work could not be loaded' : 'Loading your work…'}><ErrorNote error={query.error} onRetry={() => void query.refetch()} /></Hero>
}

function Facts({ facts }: { facts: [string, number | undefined][] }) {
  return <dl className="facts wide">{facts.map(([name, value]) => <div key={name}><dd>{value ?? 0}</dd><dt>{name}</dt></div>)}</dl>
}

type ItemPage = { content?: Item[]; totalElements?: number }

function WorkLists({ scope, list }: { scope: unknown[]; list: (query: { status?: 'BLOCKED' | 'IN_PROGRESS'; overdue?: boolean }) => Promise<ItemPage> }) {
  const blocked = useQuery({ queryKey: ['work', ...scope, 'blocked'], queryFn: () => list({ status: 'BLOCKED' }) })
  const overdue = useQuery({ queryKey: ['work', ...scope, 'overdue'], queryFn: () => list({ overdue: true }) })
  const moving = useQuery({ queryKey: ['work', ...scope, 'moving'], queryFn: () => list({ status: 'IN_PROGRESS' }) })
  return (
    <div className="wide lists">
      <ItemList title="Blocked" query={blocked} none="Nothing is blocked." />
      <ItemList title="Overdue" query={overdue} none="Nothing is overdue." />
      <ItemList title="Moving now" query={moving} none="Nothing is in progress." />
    </div>
  )
}

function ItemList({ title, query, none }: { title: string; query: { data?: ItemPage; error: unknown; isPending: boolean; refetch: () => unknown }; none: string }) {
  const items = query.data?.content ?? []
  const more = (query.data?.totalElements ?? 0) - items.length
  return (
    <section aria-label={title}>
      <h2>{title}</h2>
      {query.isPending && <Loading />}
      <ErrorNote error={query.error} onRetry={() => void query.refetch()} />
      {query.data && items.length === 0 && <p className="hint">{none}</p>}
      <ul className="items">
        {items.map((item) => (
          <li key={item.id}>
            <span className={`dot tone-${item.status?.toLowerCase()}`} aria-hidden="true" />
            <div>
              <strong>{item.title}</strong>
              <span>{[item.itemKey, item.status && STATUS_LABEL[item.status], item.dueDate && `due ${shortDate(item.dueDate)}`].filter(Boolean).join(', ')}</span>
            </div>
          </li>
        ))}
      </ul>
      {more > 0 && <p className="hint">And {more} more.</p>}
    </section>
  )
}

/** A date without a time must not move to the day before in time zones behind UTC. */
function shortDate(date: string): string {
  return new Date(`${date}T00:00:00`).toLocaleDateString(undefined, { day: 'numeric', month: 'short' })
}
