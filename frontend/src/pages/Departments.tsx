import { useState, type FormEvent } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Link, useNavigate } from 'react-router'
import { api, data } from '../api/client'
import { ApiError } from '../api/errors'
import { Dialog, ErrorNote, Field, Loading, SelectField } from '../components/ui'
import { useChange } from '../work/project'
import { headOf, useAllDepartments, type Department } from './people/useDepartments'

const isActive = (d: Department) => d.status?.toLowerCase() === 'active'
export const DepartmentStatus = ({ department }: { department: Department }) => <span className={`status tone-${isActive(department) ? 'completed' : 'cancelled'}`}>{isActive(department) ? 'Active' : 'Inactive'}</span>

/** For a Super-Admin: where departments are set up. The backend refuses everyone else. */
export function Departments() {
  const departments = useAllDepartments()
  const [creating, setCreating] = useState(false)
  const workspaces = new Map<string, Department[]>()
  for (const d of departments.data ?? []) workspaces.set(d.workspaceName ?? '', [...(workspaces.get(d.workspaceName ?? '') ?? []), d])
  return (
    <div className="wide page">
      <title>Departments, WorkTrack</title>
      <div className="title-row"><h1>Departments</h1><button type="button" onClick={() => setCreating(true)}>New department</button></div>
      <p className="lead">People and projects belong to a department. Open a department to change its settings, choose its head or make it inactive.</p>
      <ol className="chain" aria-label="How it fits together">
        <li><strong>Workspace</strong>A location of your company. It has departments.</li>
        <li><strong>Department</strong>Has a head, who is an Admin, and room for a number of people.</li>
        <li><strong>People and projects</strong>Belong to the department. Its Admins look after both.</li>
      </ol>
      <ErrorNote error={departments.error} onRetry={() => void departments.refetch()} />
      {departments.isPending && <Loading />}
      {[...workspaces].map(([workspace, list]) => (
        <section key={workspace} aria-label={workspace}>
          <h2>{workspace}</h2>
          <div className="scroll">
            <table className="rows">
              <thead><tr><th>Department</th><th>State</th><th>Head</th><th className="num">People</th><th className="num">Open projects</th><th className="num">In review</th><th className="num">Blocked</th><th className="num">Overdue</th></tr></thead>
              <tbody>
                {list.map((d) => (
                  <tr key={d.deptId}>
                    <th scope="row"><Link to={`/departments/${d.workspaceId}/${d.deptId}`}>{d.deptName ?? d.deptId}</Link> <small>{d.deptId}</small></th>
                    <td><DepartmentStatus department={d} /></td>
                    <td className={headOf(d) ? '' : 'alarm'}>{headOf(d) || 'None'}</td>
                    <td className="num">{d.employees}{d.capacity ? ` of ${d.capacity}` : ''}</td>
                    <td className="num">{isActive(d) ? d.openProjects : `${d.restingProjects} resting`}</td><td className="num">{d.pendingReviews}</td>
                    <td className={`num ${d.blockedItems ? 'alarm' : ''}`}>{d.blockedItems}</td><td className={`num ${d.overdueItems ? 'alarm' : ''}`}>{d.overdueItems}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      ))}
      {creating && <NewDepartment onClose={() => setCreating(false)} />}
    </div>
  )
}

export type Settings = { deptName: string; capacity: string; budget: string }
export const settingsBody = (s: Settings) => ({ deptName: s.deptName, capacity: Number(s.capacity), budget: s.budget ? Number(s.budget) : undefined })
const COUNT = { type: 'number', required: true, min: 1, max: 100000, step: 1 } as const

/** The fields that a new and an existing department share. */
export function SettingsFields({ value, onChange, error }: { value: Settings; onChange: (value: Settings) => void; error: unknown }) {
  const errors = error instanceof ApiError ? error.fieldErrors : {}
  const bind = (name: keyof Settings) => ({ value: value[name], error: errors[name] ?? errors[`settings.${name}`], onChange: (e: { target: { value: string } }) => onChange({ ...value, [name]: e.target.value }) })
  return (
    <>
      <Field label="Name" required maxLength={255} {...bind('deptName')} />
      <div className="grid">
        <Field label="Room for how many people" {...COUNT} {...bind('capacity')} hint="Nobody more can be approved once it is full" />
        <Field label="Budget, optional" type="number" min={0} max={9999999999.99} step="0.01" {...bind('budget')} />
      </div>
    </>
  )
}

function NewDepartment({ onClose }: { onClose: () => void }) {
  const go = useNavigate()
  const workspaces = useQuery({ queryKey: ['workspaces'], queryFn: () => data(api.GET('/workspaces/active')) })
  const [chosen, setChosen] = useState('')
  const [deptId, setDeptId] = useState('')
  const [settings, setSettings] = useState<Settings>({ deptName: '', capacity: '', budget: '' })
  const workspace = chosen || String(workspaces.data?.[0]?.workspaceId ?? '')
  const create = useChange(() => data(api.POST('/admin/workspaces/{workspaceId}/departments', { params: { path: { workspaceId: Number(workspace) } }, body: { deptId, settings: settingsBody(settings) } })),
    () => void go(`/departments/${workspace}/${deptId}`))
  const submit = (event: FormEvent) => { event.preventDefault(); create.mutate(undefined) }
  return (
    <Dialog title="New department" onClose={onClose}>
      <form onSubmit={submit}>
        <ErrorNote error={create.error ?? workspaces.error} />
        <div className="grid">
          <SelectField label="Workspace" required value={workspace} onChange={(e) => setChosen(e.target.value)}>
            {workspaces.data?.map((w) => <option key={w.workspaceId} value={w.workspaceId}>{w.workspaceName}</option>)}
          </SelectField>
          <Field label="Code" required maxLength={5} pattern="[A-Z0-9]{1,5}" title="1 to 5 letters or digits" placeholder="QA" autoComplete="off" hint="Short and permanent, such as QA" value={deptId} onChange={(e) => setDeptId(e.target.value.toUpperCase())} />
        </div>
        <SettingsFields value={settings} onChange={setSettings} error={create.error} />
        <div className="actions">
          <button type="submit" disabled={create.isPending || !workspace}>{create.isPending ? 'Saving…' : 'Create department'}</button>
          <button type="button" className="button-quiet" onClick={onClose}>Cancel</button>
        </div>
      </form>
    </Dialog>
  )
}
