import { useState } from 'react'
import { Link, useParams } from 'react-router'
import { api, data } from '../../api/client'
import { Hero } from '../../components/Hero'
import { Dialog, ErrorNote } from '../../components/ui'
import { isActive, missingIn, placeOf } from '../../work/organisation'
import { useChange } from '../../work/project'
import { useAllDepartments, type Department } from '../people/useDepartments'
import { FirstAdmin } from './FirstAdmin'
import { NewDepartment } from './NewDepartment'
import { count, DepartmentCards, NotSet, State } from './parts'
import { useWorkspaces, type Workspace } from './useWorkspaces'
import { WorkspaceForm } from './WorkspaceForm'

const place = <Link to="/departments">Workspaces and departments</Link>

export function WorkspacePage() {
  const id = Number(useParams().workspaceId)
  const workspaces = useWorkspaces()
  const departments = useAllDepartments()
  const w = workspaces.data?.find((x) => x.workspaceId === id)
  const error = workspaces.error ?? departments.error
  if (!w || !departments.data) {
    return <Hero place={place} title={error ? 'The workspace could not be loaded' : w || workspaces.isPending ? 'Loading the workspace…' : 'There is no such workspace'}><ErrorNote error={error} onRetry={() => void Promise.all([workspaces.refetch(), departments.refetch()])} /></Hero>
  }
  return <Content key={id} workspace={w} departments={departments.data.filter((d) => d.workspaceId === id)} />
}

function Content({ workspace: w, departments }: { workspace: Workspace; departments: Department[] }) {
  const [open, setOpen] = useState<'edit' | 'status' | 'department' | 'admin' | null>(null)
  const close = () => setOpen(null)
  const active = isActive(w)
  const missing = missingIn(w, departments)
  const steps = [
    { name: 'Create workspace', done: true },
    { name: 'Add a department', done: !missing.includes('department') },
    { name: 'Add the first Admin', done: !missing.includes('admin') },
  ]
  const next = steps.find((s) => !s.done)
  const facts = [['City', w.city], ['State', w.state], ['Country', w.country], ['Address', w.address], ['Headquarters', w.headquartersName]] as const
  return (
    <div className="project-area">
      <Hero compact place={<>{place}{placeOf(w) && `, ${placeOf(w)}`}</>} title={w.workspaceName || `Workspace ${w.workspaceId}`}>
        <p className="hero-status"><State of={w} />{!active && ' Its departments and projects rest and can only be read.'}</p>
      </Hero>
      {next && (
        <div className="guide"><div className="wide">
          <ol aria-label="Setup">
            {steps.map((s, i) => <li key={s.name} className={s.done ? 'guide-done' : s === next ? 'guide-next' : ''} aria-current={s === next ? 'step' : undefined}><span><span>{s.done ? <><span aria-hidden="true">✓</span><span className="sr-only">Done: </span></> : i + 1}</span>{s.name}</span></li>)}
          </ol>
          <button type="button" onClick={() => setOpen(missing[0]!)}>{missing[0] === 'department' ? 'Add department' : 'Add Admin'}</button>
        </div></div>
      )}
      <div className="wide page">
        <div className="split org-page">
          <div>
            <section aria-labelledby="departments">
              <div className="title-row"><h2 id="departments">Departments</h2></div>
              {departments.length || active ? <DepartmentCards departments={departments} label="Departments" onAdd={active ? () => setOpen('department') : undefined} /> : <p className="muted">No departments.</p>}
            </section>
          </div>
          <section className="aside" aria-labelledby="facts">
            <div className="title-row"><h2 id="facts">Details</h2><button type="button" className="button-quiet" onClick={() => setOpen('edit')}>Edit</button></div>
            <dl className="details">
              {facts.map(([name, value]) => <div key={name}><dt>{name}</dt><dd>{value || <NotSet />}</dd></div>)}
              <div><dt>People</dt><dd>{w.employees}</dd></div>
              <div><dt>Admins</dt><dd>{w.activeAdmins}</dd></div>
              <div><dt>{active ? 'Unfinished projects' : 'Resting projects'}</dt><dd>{w.unfinishedProjects}</dd></div>
            </dl>
            <p className="links">{Boolean(w.employees) && <Link to={`/people/employees?workspace=${w.workspaceId}`}>People</Link>}<Link to={`/audit-log?department=${w.workspaceId}:`}>Audit log</Link></p>
          </section>
          <section aria-labelledby="state">
            <h2 id="state">{active ? 'Close the workspace' : 'Open the workspace again'}</h2>
            <p className="hint">{active ? 'Everything in it rests. Nothing is deleted.' : 'Work continues where it stopped.'}</p>
            <div className="actions"><button type="button" className={active ? 'button-quiet' : ''} onClick={() => setOpen('status')}>{active ? 'Make inactive' : 'Make active'}</button></div>
          </section>
        </div>
      </div>
      {open === 'edit' && <WorkspaceForm workspace={w} onClose={close} />}
      {open === 'status' && <StatusDialog workspace={w} onClose={close} />}
      {open === 'department' && <NewDepartment workspaceId={w.workspaceId} onClose={close} />}
      {open === 'admin' && <FirstAdmin departments={departments} onClose={close} />}
    </div>
  )
}

function StatusDialog({ workspace: w, onClose }: { workspace: Workspace; onClose: () => void }) {
  const [active] = useState(isActive(w)) // the question must not turn around while the answer is saved
  const change = useChange(() => data(api.PATCH('/admin/workspaces/{workspaceId}/status', { params: { path: { workspaceId: w.workspaceId! } }, body: { newStatus: active ? 'Inactive' : 'Active' } })), onClose)
  return (
    <Dialog title={`Make ${w.workspaceName} ${active ? 'inactive' : 'active'}?`} onClose={onClose}>
      <ErrorNote error={change.error} />
      {active
        ? <ul><li>{count(w.departments, 'department')} and {count(w.unfinishedProjects, 'project')} rest and can only be read.</li><li>Nobody can apply or be approved.</li><li>{w.employees === 1 ? '1 person keeps' : `${w.employees} people keep`} their account.</li></ul>
        : <p>Work continues where it stopped. Departments that were inactive before stay inactive.</p>}
      <div className="actions">
        <button type="button" className={active ? 'button-danger' : ''} disabled={change.isPending} onClick={() => change.mutate(undefined)}>{active ? 'Make inactive' : 'Make active'}</button>
        <button type="button" className="button-quiet" onClick={onClose}>Not now</button>
      </div>
    </Dialog>
  )
}
