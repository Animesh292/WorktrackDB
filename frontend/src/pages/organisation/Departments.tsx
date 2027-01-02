import { useState } from 'react'
import { Link } from 'react-router'
import { ErrorNote, Field, Intro, Loading, SelectField } from '../../components/ui'
import { gapOf, isActive, isOpen, missingIn, placeOf } from '../../work/organisation'
import { headOf, useAllDepartments, type Department } from '../people/useDepartments'
import { NewDepartment } from './NewDepartment'
import { count, DepartmentCards, State } from './parts'
import { useWorkspaces } from './useWorkspaces'
import { WorkspaceForm } from './WorkspaceForm'

const SHOW: Record<string, { label: string; fits: (d: Department) => boolean }> = {
  '': { label: 'All', fits: () => true },
  open: { label: 'Active', fits: isOpen },
  attention: { label: 'Needs a head or places', fits: (d) => gapOf(d) !== null },
  inactive: { label: 'Inactive', fits: (d) => !isOpen(d) },
}

/** For a Super-Admin: where workspaces and departments are set up. The backend refuses everyone else. */
export function Departments() {
  const workspaces = useWorkspaces()
  const departments = useAllDepartments()
  const [dialog, setDialog] = useState<'workspace' | { department?: number } | null>(null)
  const [text, setText] = useState('')
  const [show, setShow] = useState('')
  const close = () => setDialog(null)
  const words = text.trim().toLowerCase()
  const filtered = Boolean(words || show)
  const error = workspaces.error ?? departments.error
  const groups = !workspaces.data || !departments.data ? [] : workspaces.data.map((w) => {
    const own = departments.data.filter((d) => d.workspaceId === w.workspaceId)
    const byWorkspace = (w.workspaceName ?? '').toLowerCase().includes(words)
    return { w, own, shown: own.filter((d) => SHOW[show]!.fits(d) && (byWorkspace || [d.deptName, d.deptId, headOf(d)].some((x) => x?.toLowerCase().includes(words)))) }
  }).filter((g) => g.shown.length || !filtered)

  return (
    <div className="wide page projects-page">
      <title>Workspaces and departments, WorkTrack</title>
      <div className="title-row">
        <h1>Workspaces and departments</h1>
        {workspaces.data && <div className="actions"><button type="button" className="button-quiet" onClick={() => setDialog('workspace')}>New workspace</button>
          {workspaces.data.some(isActive) && <button type="button" onClick={() => setDialog({})}>New department</button>}</div>}
      </div>
      <Intro>Locations, their departments, heads and places.</Intro>
      <ErrorNote error={error} onRetry={() => void Promise.all([workspaces.refetch(), departments.refetch()])} />
      {!error && (workspaces.isPending || departments.isPending) && <Loading />}
      {Boolean(departments.data?.length) && workspaces.data && (
        <form className="filters" onSubmit={(e) => e.preventDefault()}>
          <Field label="Search" type="search" placeholder="Department, code, head or workspace" value={text} onChange={(e) => setText(e.target.value)} />
          <SelectField label="State" value={show} onChange={(e) => setShow(e.target.value)}>
            {Object.entries(SHOW).map(([value, { label }]) => <option key={value} value={value}>{label}</option>)}
          </SelectField>
        </form>
      )}
      {workspaces.data?.length === 0 && <p className="empty-state"><strong>No workspace yet</strong>Create the first one.</p>}
      {filtered && groups.length === 0 && departments.data && <p className="empty-state"><strong>No department matches</strong>Change or clear a filter.</p>}
      {groups.map(({ w, own, shown }) => {
        const missing = missingIn(w, own)
        return (
          <section key={w.workspaceId} className="workspace" aria-label={w.workspaceName}>
            <header>
              <div>
                <h2><Link to={`/workspaces/${w.workspaceId}`}>{w.workspaceName || `Workspace ${w.workspaceId}`}</Link>{!isActive(w) && <State of={w} />}</h2>
                <p>{[placeOf(w), count(w.departments, 'department'), count(w.employees, 'person', 'people')].filter(Boolean).map((x) => <span key={x}>{x}</span>)}</p>
              </div>
              {missing.length > 0 && <Link className="button-link" to={`/workspaces/${w.workspaceId}`}>Finish setup</Link>}
            </header>
            {shown.length || (isActive(w) && !filtered) ? <DepartmentCards departments={shown} label={`Departments of ${w.workspaceName}`} onAdd={isActive(w) && !filtered ? () => setDialog({ department: w.workspaceId }) : undefined} /> : <p className="muted">No departments.</p>}
          </section>
        )
      })}
      {dialog === 'workspace' && <WorkspaceForm onClose={close} />}
      {dialog && dialog !== 'workspace' && <NewDepartment workspaceId={dialog.department} onClose={close} />}
    </div>
  )
}
