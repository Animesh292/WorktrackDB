import { useState, type FormEvent } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Link, useSearchParams } from 'react-router'
import { api, data } from '../../api/client'
import type { components } from '../../api/schema'
import { useMe } from '../../auth/useMe'
import { Dialog, ErrorNote, Field, Loading, Pager, SelectField, usePage } from '../../components/ui'
import { nameAndId, personName } from '../../work/names'
import { actionsFor, rolesToGive, type Action, type Employee, type SystemRole } from '../../work/people'
import { useChange } from '../../work/project'
import { TemporaryPassword } from './TemporaryPassword'
import { placeKey, useDepartments } from './useDepartments'

const LABEL: Record<Action, string> = { role: 'Change role', password: 'Reset password', suspend: 'Suspend', activate: 'Activate', terminate: 'Terminate' }
const TONE = { Active: 'completed', Suspended: 'in_progress', Terminated: 'cancelled' }

type Open = { kind: 'action'; action: Action; employee: Employee } | { kind: 'by-id' } | null

export function Employees() {
  const me = useMe().data
  const page = usePage()
  const [params, setParams] = useSearchParams()
  const { places, error, everywhere } = useDepartments()
  const place = places.find((p) => placeKey(p) === params.get('department')) ?? places[0]
  const [open, setOpen] = useState<Open>(null)
  const close = () => setOpen(null)
  const path = { workspaceId: place?.workspaceId ?? 0, deptId: place?.deptId ?? '' }
  const list = useQuery({
    queryKey: ['dashboard', 'department', path.workspaceId, path.deptId, 'employees', page],
    queryFn: () => data(api.GET('/dashboards/department/{workspaceId}/{deptId}/employees', { params: { path, query: { page, size: 20 } } })),
    enabled: Boolean(place),
  })

  return (
    <section aria-labelledby="employees">
      <div className="title-row">
        <h2 id="employees">Employees</h2>
        {everywhere && <button type="button" className="button-quiet" onClick={() => setOpen({ kind: 'by-id' })}>Manage by employee id</button>}
      </div>
      {places.length > 1 && (
        <div className="filters">
          <SelectField label="Department" value={place ? placeKey(place) : ''} onChange={(e) => setParams({ department: e.target.value })}>
            {places.map((p) => <option key={placeKey(p)} value={placeKey(p)}>{p.deptName}, {p.workspaceName}</option>)}
          </SelectField>
        </div>
      )}
      {everywhere && place && (
        <p className="note">
          <span>Department head: <strong>{place.head ? place.headName : 'nobody'}</strong>{!place.head && '. Applications to this department cannot be approved without one.'}</span>
          <Link to={`/departments/${place.workspaceId}/${place.deptId}`}>Department settings</Link>
        </p>
      )}
      <ErrorNote error={error ?? list.error} onRetry={() => void list.refetch()} />
      {list.isLoading && <Loading />}
      {list.data?.totalElements === 0 && <p>Nobody works in this department yet.</p>}
      <ul className="item-list" aria-label="Employees">
        {list.data?.content?.map((e) => (
          <li key={e.empId} className="item-row">
            <span className={`status tone-${TONE[e.employeeStatus ?? 'Active']}`}>{e.employeeStatus}</span>
            <div>
              <strong>{personName(e)}{e.empId === me?.empId && ' (you)'}</strong>
              <span>{e.role}, {e.empId}</span>
            </div>
            <span className="when">{[`${e.openItems} open`, `${e.inReviewItems} in review`, e.blockedItems ? `${e.blockedItems} blocked` : '', e.overdueItems ? `${e.overdueItems} overdue` : '', `${e.completedItems} completed`].filter(Boolean).join(', ')}</span>
            {me && actionsFor(me, e).length > 0 && (
              <div className="row-actions">
                {actionsFor(me, e).map((action) => <button key={action} type="button" className="button-quiet" onClick={() => setOpen({ kind: 'action', action, employee: e })}>{LABEL[action]}</button>)}
              </div>
            )}
          </li>
        ))}
      </ul>
      {list.data && <Pager data={list.data} />}
      {open?.kind === 'action' && <ActionDialog action={open.action} employee={open.employee} onClose={close} />}
      {open?.kind === 'by-id' && <ById onChoose={(action, empId) => setOpen({ kind: 'action', action, employee: { empId } })} onClose={close} />}
    </section>
  )
}

const TEXT: Record<Action, string> = {
  role: 'The new role applies from their next request.',
  password: 'Make sure the request really comes from them: in person, or by calling a number you already have. The old password stops working and they are signed out everywhere.',
  suspend: 'They cannot sign in or use WorkTrack until they are activated again. Their work stays assigned.',
  activate: 'They can sign in again. Someone who was still signed in before the suspension can continue without signing in again.',
  terminate: 'This is final: the account can never be activated again. They disappear from this list, and their history stays.',
}

function ActionDialog({ action, employee, onClose }: { action: Action; employee: Employee; onClose: () => void }) {
  const me = useMe().data
  const roles = rolesToGive(me?.role, employee.role)
  const [role, setRole] = useState<SystemRole>(roles[0] ?? 'Staff')
  const empId = employee.empId ?? ''
  const [reset, setReset] = useState<components['schemas']['TemporaryPasswordDTO'] | null>(null)
  const run = useChange(async () => {
    if (action === 'password') return setReset(await data(api.POST('/employee-action/reset-password/{empId}', { params: { path: { empId } } })))
    const options = { params: { path: { empId } }, parseAs: 'text' as const }
    if (action === 'role') await api.POST('/employee-action/change-role/{empId}', { ...options, body: { requestedRole: role } })
    else if (action === 'suspend') await api.POST('/employee-action/suspend/{empId}', options)
    else if (action === 'activate') await api.POST('/employee-action/activate/{empId}', options)
    else await api.POST('/employee-action/terminate/{empId}', options)
    onClose()
  })
  const submit = (event: FormEvent) => { event.preventDefault(); run.mutate(undefined) }
  if (reset) {
    return (
      <TemporaryPassword title={`New password for ${personName(employee)}`} empId={reset.empId} workEmail={reset.workEmail} password={reset.temporaryPassword} onClose={onClose}>
        Tell them in person or by phone. <strong>The temporary password is shown only now.</strong> They choose their own when they sign in, and get a notification that you did this.
      </TemporaryPassword>
    )
  }
  return (
    <Dialog title={`${LABEL[action]}: ${nameAndId(employee)}`} onClose={onClose}>
      <form onSubmit={submit}>
        <ErrorNote error={run.error} />
        <p>{TEXT[action]}</p>
        {action === 'role' && (
          <SelectField label="New role" value={role} onChange={(e) => setRole(e.target.value as SystemRole)}>
            {roles.map((r) => <option key={r}>{r}</option>)}
          </SelectField>
        )}
        <div className="actions">
          <button type="submit" disabled={run.isPending}>{run.isPending ? 'Saving…' : LABEL[action]}</button>
          <button type="button" className="button-quiet" onClick={onClose}>Not now</button>
        </div>
      </form>
    </Dialog>
  )
}

/** Super-Admins belong to no department, so no list contains them. */
function ById({ onChoose, onClose }: { onChoose: (action: Action, empId: string) => void; onClose: () => void }) {
  const [empId, setEmpId] = useState('')
  const [action, setAction] = useState<Action>('role')
  const submit = (event: FormEvent) => { event.preventDefault(); onChoose(action, empId.trim().toUpperCase()) }
  return (
    <Dialog title="Manage by employee id" onClose={onClose}>
      <form onSubmit={submit}>
        <p>For Super-Admins and others who are in no department.</p>
        <Field label="Employee id" required placeholder="EM000123" autoComplete="off" value={empId} onChange={(e) => setEmpId(e.target.value)} />
        <SelectField label="Action" value={action} onChange={(e) => setAction(e.target.value as Action)}>
          {Object.entries(LABEL).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
        </SelectField>
        <div className="actions">
          <button type="submit">Continue</button>
          <button type="button" className="button-quiet" onClick={onClose}>Cancel</button>
        </div>
      </form>
    </Dialog>
  )
}
