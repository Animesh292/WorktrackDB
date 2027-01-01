import { useState, type FormEvent, type ReactNode } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Link, useParams } from 'react-router'
import { api, data } from '../api/client'
import { Dialog, ErrorNote, Loading, SelectField } from '../components/ui'
import { percent } from '../work/health'
import { nameAndId } from '../work/names'
import { useChange } from '../work/project'
import { DepartmentStatus, SettingsFields, settingsBody, type Settings } from './Departments'
import { headOf, useAllDepartments, type Department } from './people/useDepartments'

const projects = (n = 0) => (n === 1 ? '1 project' : `${n} projects`)
const pathOf = (d: Department) => ({ workspaceId: d.workspaceId!, deptId: d.deptId! })

/** One department: its settings, its head, what belongs to it, and whether it is active. */
export function DepartmentPage() {
  const { workspaceId, deptId } = useParams()
  const all = useAllDepartments()
  const d = all.data?.find((x) => String(x.workspaceId) === workspaceId && x.deptId === deptId)
  return (
    <div className="wide page">
      <title>{`${d?.deptName ?? 'Department'}, WorkTrack`}</title>
      <p className="crumb"><Link to="/departments">Departments</Link>{d && ` / ${d.workspaceName}`}</p>
      {!d && <h1>{all.isPending ? 'Department' : all.error ? 'The department could not be loaded' : 'There is no such department'}</h1>}
      <ErrorNote error={all.error} onRetry={() => void all.refetch()} />
      {all.isPending && <Loading />}
      {d && <Configuration key={`${d.workspaceId}:${d.deptId}`} department={d} all={all.data!} />}
    </div>
  )
}

function Panel({ title, children }: { title: string; children: ReactNode }) {
  return <section className="panel" aria-label={title}><header><h2>{title}</h2></header>{children}</section>
}

function Configuration({ department: d, all }: { department: Department; all: Department[] }) {
  const [open, setOpen] = useState<'status' | 'head' | null>(null)
  const key = `${d.workspaceId}:${d.deptId}`
  const active = d.status?.toLowerCase() === 'active'
  const waiting = active ? d.openProjects : d.restingProjects
  return (
    <>
      <div className="title-row"><h1>{d.deptName ?? d.deptId}</h1><DepartmentStatus department={d} /></div>
      {!active && <p className="note"><span>This department is inactive. Its {projects(waiting)} can only be read, and nobody can apply or be approved for it.</span><button type="button" onClick={() => setOpen('status')}>Make active</button></p>}
      <div className="settings">
        <Panel title="Settings"><SettingsForm department={d} /></Panel>
        <Panel title="Head">
          <p className="big">{headOf(d) || 'Nobody'}</p>
          <p className="muted">{d.departmentHeadEmpId ? 'Leads the department.' : 'Without a head, applications to this department cannot be approved.'}</p>
          <div className="actions"><button type="button" className="button-quiet" onClick={() => setOpen('head')}>{d.departmentHeadEmpId ? 'Change head' : 'Choose a head'}</button></div>
        </Panel>
        <Panel title="People">
          <p className="big">{d.employees}{d.capacity ? <small> of {d.capacity} places taken</small> : null}</p>
          {d.capacity ? <span className="bar" aria-hidden="true"><i style={{ width: `${Math.min(100, percent(d.employees, d.capacity))}%` }} /></span> : null}
          <p><Link to={`/people/employees?department=${key}`}>See the people</Link></p>
        </Panel>
        <Panel title="Projects">
          <p className="big">{waiting}<small> {active ? 'open' : 'resting'}</small></p>
          <p className="muted">A project belongs to the department that was chosen when it was created.</p>
          <p className="links"><Link to={`/projects?department=${key}`}>See the projects</Link><Link to={`/?department=${key}`}>Dashboard</Link><Link to={`/audit-log?department=${key}`}>Audit log</Link></p>
        </Panel>
        {active && (
          <Panel title="Make inactive">
            <p>Use this when the department pauses or closes. Its {projects(waiting)} can then only be read, and nobody can apply for it or be approved. People can still sign in, and nothing is deleted. You can make it active again at any time.</p>
            <div className="actions"><button type="button" className="button-danger" onClick={() => setOpen('status')}>Make inactive</button></div>
          </Panel>
        )}
      </div>
      {open === 'status' && <StatusDialog department={d} active={active} waiting={waiting} onClose={() => setOpen(null)} />}
      {open === 'head' && <HeadDialog department={d} all={all} onClose={() => setOpen(null)} />}
    </>
  )
}

const settingsOf = (d: Department): Settings => ({ deptName: d.deptName ?? '', capacity: String(d.capacity ?? ''), budget: String(d.budget ?? '') })

function SettingsForm({ department: d }: { department: Department }) {
  // Only what the person changes is kept here, so that the form follows a rollback or somebody else's change
  const [edited, setEdited] = useState<Settings | null>(null)
  const [saved, setSaved] = useState(false)
  const value = edited ?? settingsOf(d)
  const save = useChange(() => data(api.PUT('/admin/workspaces/{workspaceId}/departments/{deptId}', { params: { path: pathOf(d) }, body: settingsBody(value) })), () => setSaved(true))
  const submit = (event: FormEvent) => { event.preventDefault(); save.mutate(undefined) }
  return (
    <form onSubmit={submit}>
      <ErrorNote error={save.error} />
      <dl className="details"><dt>Code</dt><dd>{d.deptId}</dd><dt>Workspace</dt><dd>{d.workspaceName}</dd></dl>
      <SettingsFields value={value} onChange={(next) => { setEdited(next); setSaved(false) }} error={save.error} />
      <div className="actions">
        <button type="submit" disabled={save.isPending || !edited || saved}>{save.isPending ? 'Saving…' : 'Save settings'}</button>
        {saved && <p className="saved" role="status">Saved</p>}
      </div>
    </form>
  )
}

function StatusDialog({ department: d, active, waiting, onClose }: { department: Department; active: boolean; waiting?: number; onClose: () => void }) {
  const change = useChange(() => data(api.PATCH('/admin/workspaces/{workspaceId}/departments/{deptId}/status', { params: { path: pathOf(d) }, body: { newStatus: active ? 'Inactive' : 'Active' } })), onClose)
  return (
    <Dialog title={`Make ${d.deptName ?? d.deptId} ${active ? 'inactive' : 'active'}?`} onClose={onClose}>
      <ErrorNote error={change.error} />
      {active
        ? <ul><li>{projects(waiting)} will rest: everyone can read them, nobody can change them.</li><li>Nobody can apply for the department or be approved.</li><li>Its {d.employees === 1 ? '1 person keeps' : `${d.employees} people keep`} their account.</li></ul>
        : <p>Work on {projects(waiting)} continues where it stopped, and people can apply again.</p>}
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
        <SelectField label="Head" value={chosen} onChange={(e) => setChosen(e.target.value)} hint={`Active Admins of ${d.workspaceName}. Somebody else can become an Admin under People.`}>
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
