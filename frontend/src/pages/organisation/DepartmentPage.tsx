import { useState, type FormEvent } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Link, useParams } from 'react-router'
import { api, data } from '../../api/client'
import { Hero } from '../../components/Hero'
import { Avatar } from '../../components/Person'
import { ProjectRows } from '../../components/ProjectRows'
import { Dialog, ErrorNote, Loading, SelectField } from '../../components/ui'
import { nameAndId, personName } from '../../work/names'
import { gapOf, isActive, isOpen } from '../../work/organisation'
import { useChange } from '../../work/project'
import { headOf, useAllDepartments, type Department } from '../people/useDepartments'
import { FirstAdmin } from './FirstAdmin'
import { SettingsFields, settingsBody, type Settings } from './NewDepartment'
import { count, NotSet, Places, State } from './parts'
import { useWorkspaces } from './useWorkspaces'

const SHOWN = 5
const pathOf = (d: Department) => ({ workspaceId: d.workspaceId!, deptId: d.deptId! })

/** One department: its head, its people and projects, its settings, and whether it is active. */
export function DepartmentPage() {
  const { workspaceId, deptId } = useParams()
  const all = useAllDepartments()
  const d = all.data?.find((x) => String(x.workspaceId) === workspaceId && x.deptId === deptId)
  const place = <Link to="/departments">Workspaces and departments</Link>
  if (!d) return <Hero place={place} title={all.isPending ? 'Loading the department…' : all.error ? 'The department could not be loaded' : 'There is no such department'}><ErrorNote error={all.error} onRetry={() => void all.refetch()} /></Hero>
  return <Content key={`${workspaceId}:${deptId}`} department={d} all={all.data!} />
}

function Content({ department: d, all }: { department: Department; all: Department[] }) {
  const [dialog, setDialog] = useState<'status' | 'head' | 'first-admin' | 'settings' | null>(null)
  const close = () => setDialog(null)
  const workspaces = useWorkspaces()
  const workspace = workspaces.data?.find((w) => w.workspaceId === d.workspaceId)
  const key = `${d.workspaceId}:${d.deptId}`
  const path = pathOf(d)
  const people = useQuery({
    queryKey: ['dashboard', 'department', path.workspaceId, path.deptId, 'employees', 'first'],
    queryFn: () => data(api.GET('/dashboards/department/{workspaceId}/{deptId}/employees', { params: { path, query: { size: SHOWN } } })),
  })
  const projects = useQuery({ queryKey: ['projects', 'of', key], queryFn: () => data(api.GET('/portfolio/projects', { params: { query: { ...path, size: SHOWN } } })) })
  const active = isActive(d)
  const open = isOpen(d)
  const gap = gapOf(d)
  const head = headOf(d)
  // In a workspace without an Admin there is nobody to choose
  const chooseHead = () => setDialog(active && workspace?.activeAdmins === 0 ? 'first-admin' : 'head')
  const figures = [['Open projects', d.openProjects], ['In review', d.pendingReviews], ['Blocked', d.blockedItems], ['Overdue', d.overdueItems]] as const
  return (
    <div className="project-area">
      <Hero compact place={<><Link to="/departments">Workspaces and departments</Link>, <Link to={`/workspaces/${d.workspaceId}`}>{d.workspaceName}</Link>, {d.deptId}</>} title={d.deptName ?? d.deptId ?? ''}>
        <p className="hero-status"><State of={d} />{!active ? ' Its projects rest and can only be read.' : !open && <> The workspace is inactive, so this department rests.</>}</p>
      </Hero>
      <div className="wide page">
        {gap && <p className="note note-open"><span>{gap.text}</span><button type="button" onClick={gap.label === 'Full' ? () => setDialog('settings') : chooseHead}>{gap.label === 'Full' ? 'Change places' : workspace?.activeAdmins === 0 ? 'Add first Admin' : 'Choose a head'}</button></p>}
        <div className="split org-page">
          <div>
            <dl className="figures">{figures.map(([name, n]) => <div key={name}><dt>{name}</dt><dd className={n && (name === 'Blocked' || name === 'Overdue') ? 'alarm' : ''}>{n}</dd></div>)}</dl>
            <section aria-labelledby="people">
              <div className="title-row"><h2 id="people">People</h2>{Boolean(d.employees) && <p className="row-links"><Link to={`/people/employees?department=${key}`}>All {d.employees}</Link></p>}</div>
              <ErrorNote error={people.error} onRetry={() => void people.refetch()} />
              {people.isPending && <Loading />}
              {people.data?.totalElements === 0 && <p className="muted">Nobody yet. People register, then you approve them under <Link to="/people">People</Link>.</p>}
              <ul className="members" aria-label="People">
                {people.data?.content?.map((e) => (
                  <li key={e.empId}>
                    <div className="member"><Avatar name={personName(e)} /><div><strong>{personName(e)}</strong><span>{e.role}, {e.empId}</span></div></div>
                    {e.employeeStatus !== 'Active' && <span className="status tone-cancelled">{e.employeeStatus}</span>}
                    <span>{count(e.openItems, 'open item')}</span>
                  </li>
                ))}
              </ul>
            </section>
            <section aria-labelledby="projects">
              <div className="title-row"><h2 id="projects">Projects</h2><p className="row-links">{Boolean(projects.data?.totalElements) && <Link to={`/projects?department=${key}`}>All {projects.data?.totalElements}</Link>}<Link to={`/?department=${key}`}>Dashboard</Link></p></div>
              <ErrorNote error={projects.error} onRetry={() => void projects.refetch()} />
              {projects.data?.totalElements === 0 && <p className="muted">No projects yet.</p>}
              <ProjectRows projects={projects.data?.content ?? []} label="Projects" />
            </section>
          </div>
          <div className="aside-stack">
            <section className="aside" aria-label="Head">
              <div className="title-row"><h2>Head</h2><button type="button" className="button-quiet" disabled={!open} onClick={chooseHead}>{head ? 'Change' : 'Choose'}</button></div>
              <p className="dept-head"><Avatar name={head} /><span>{head || 'Nobody'}<small>{head ? d.departmentHeadEmpId : 'Needed to approve people'}</small></span></p>
            </section>
            <section className="aside" aria-label="Details">
              <div className="title-row"><h2>Details</h2><button type="button" className="button-quiet" onClick={() => setDialog('settings')}>Edit</button></div>
              <Places department={d} />
              <dl className="details">
                <div><dt>Workspace</dt><dd><Link to={`/workspaces/${d.workspaceId}`}>{d.workspaceName}</Link></dd></div>
                <div><dt>Code</dt><dd>{d.deptId}</dd></div>
                <div><dt>Budget</dt><dd>{d.budget != null ? d.budget.toLocaleString('en-IN', { maximumFractionDigits: 2 }) : <NotSet />}</dd></div>
              </dl>
              <p className="links"><Link to={`/audit-log?department=${key}`}>Audit log</Link></p>
            </section>
          </div>
          <section aria-labelledby="state">
            <h2 id="state">{active ? 'Close the department' : 'Open the department again'}</h2>
            <p className="hint">{active ? 'Its projects rest. Nothing is deleted.' : 'Work continues where it stopped.'}</p>
            <div className="actions"><button type="button" className={active ? 'button-quiet' : ''} onClick={() => setDialog('status')}>{active ? 'Make inactive' : 'Make active'}</button></div>
          </section>
        </div>
      </div>
      {dialog === 'status' && <StatusDialog department={d} onClose={close} />}
      {dialog === 'head' && <HeadDialog department={d} all={all} onClose={close} />}
      {dialog === 'first-admin' && <FirstAdmin departments={[d]} onClose={close} />}
      {dialog === 'settings' && <SettingsDialog department={d} onClose={close} />}
    </div>
  )
}

function SettingsDialog({ department: d, onClose }: { department: Department; onClose: () => void }) {
  const [value, setValue] = useState<Settings>({ deptName: d.deptName ?? '', capacity: String(d.capacity ?? ''), budget: String(d.budget ?? '') })
  const save = useChange(() => data(api.PUT('/admin/workspaces/{workspaceId}/departments/{deptId}', { params: { path: pathOf(d) }, body: settingsBody(value) })), onClose)
  const submit = (event: FormEvent) => { event.preventDefault(); save.mutate(undefined) }
  return (
    <Dialog title="Edit department" onClose={onClose}>
      <form onSubmit={submit}>
        <ErrorNote error={save.error} />
        <SettingsFields value={value} onChange={setValue} error={save.error} people={d.employees} />
        <div className="actions">
          <button type="submit" disabled={save.isPending}>{save.isPending ? 'Saving…' : 'Save'}</button>
          <button type="button" className="button-quiet" onClick={onClose}>Cancel</button>
        </div>
      </form>
    </Dialog>
  )
}

function StatusDialog({ department: d, onClose }: { department: Department; onClose: () => void }) {
  const [active] = useState(isActive(d)) // the question must not turn around while the answer is saved
  const unfinished = count((d.openProjects ?? 0) + (d.restingProjects ?? 0), 'project')
  const change = useChange(() => data(api.PATCH('/admin/workspaces/{workspaceId}/departments/{deptId}/status', { params: { path: pathOf(d) }, body: { newStatus: active ? 'Inactive' : 'Active' } })), onClose)
  return (
    <Dialog title={`Make ${d.deptName ?? d.deptId} ${active ? 'inactive' : 'active'}?`} onClose={onClose}>
      <ErrorNote error={change.error} />
      {active
        ? <ul><li>{unfinished} will rest and can only be read.</li><li>Nobody can apply or be approved.</li><li>{d.employees === 1 ? '1 person keeps' : `${d.employees} people keep`} their account.</li></ul>
        : <p>Work on {unfinished} continues where it stopped.</p>}
      <div className="actions">
        <button type="button" className={active ? 'button-danger' : ''} disabled={change.isPending} onClick={() => change.mutate(undefined)}>{active ? 'Make inactive' : 'Make active'}</button>
        <button type="button" className="button-quiet" onClick={onClose}>Not now</button>
      </div>
    </Dialog>
  )
}

/** The head is an active Admin of the same workspace, also of another department. */
function HeadDialog({ department: d, all, onClose }: { department: Department; all: Department[]; onClose: () => void }) {
  const [chosen, setChosen] = useState(d.departmentHeadEmpId ?? '')
  const places = all.filter((x) => x.workspaceId === d.workspaceId && x.employees)
  const admins = useQuery({
    queryKey: ['dashboard', 'workspace', d.workspaceId, 'admins'],
    queryFn: async () => {
      const pages = await Promise.all(places.flatMap((p) => Array.from({ length: Math.ceil((p.employees ?? 0) / 100) }, (_, page) =>
        data(api.GET('/dashboards/department/{workspaceId}/{deptId}/employees', { params: { path: pathOf(p), query: { page, size: 100 } } })).then((r) => (r.content ?? []).map((e) => ({ ...e, deptName: p.deptName ?? p.deptId }))))))
      // Somebody who works in two departments is listed once
      return [...new Map(pages.flat().filter((e) => e.role === 'Admin' && e.employeeStatus === 'Active').map((e) => [e.empId, e])).values()]
    },
  })
  const save = useChange(() => {
    const options = { params: { path: pathOf(d) } }
    return chosen
      ? data(api.PUT('/admin/workspaces/{workspaceId}/departments/{deptId}/head', { ...options, body: { empId: chosen } }))
      : data(api.DELETE('/admin/workspaces/{workspaceId}/departments/{deptId}/head', options))
  }, onClose)
  const submit = (event: FormEvent) => { event.preventDefault(); save.mutate(undefined) }
  const missing = d.departmentHeadEmpId && !admins.data?.some((a) => a.empId === d.departmentHeadEmpId)
  return (
    <Dialog title={`Head of ${d.deptName ?? d.deptId}`} onClose={onClose}>
      <form onSubmit={submit}>
        <ErrorNote error={save.error ?? admins.error} />
        <SelectField label="Head" value={chosen} onChange={(e) => setChosen(e.target.value)} hint={`Active Admins of ${d.workspaceName}. Make somebody an Admin under People.`}>
          <option value="">Nobody</option>
          {missing && <option value={d.departmentHeadEmpId}>{headOf(d)}</option>}
          {admins.data?.map((a) => <option key={a.empId} value={a.empId}>{nameAndId(a)}, {a.deptName}</option>)}
        </SelectField>
        {!chosen && <p>Applications to this department cannot be approved until it has a head.</p>}
        <div className="actions">
          <button type="submit" disabled={save.isPending || chosen === (d.departmentHeadEmpId ?? '')}>{save.isPending ? 'Saving…' : 'Save head'}</button>
          <button type="button" className="button-quiet" onClick={onClose}>Cancel</button>
        </div>
      </form>
    </Dialog>
  )
}
