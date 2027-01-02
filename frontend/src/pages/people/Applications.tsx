import { useState, type FormEvent } from 'react'
import { useQuery } from '@tanstack/react-query'
import { useSearchParams } from 'react-router'
import { api, data } from '../../api/client'
import type { components } from '../../api/schema'
import { useMe } from '../../auth/useMe'
import { Dialog, ErrorNote, Loading, Pager, SelectField, usePage } from '../../components/ui'
import { rolesToGive, type SystemRole } from '../../work/people'
import { useChange } from '../../work/project'
import { useWorkspaces } from '../organisation/useWorkspaces'
import { TemporaryPassword } from './TemporaryPassword'
import { placeKey, useDepartments } from './useDepartments'

type Application = components['schemas']['RegistrationSummaryDTO']
type Created = components['schemas']['EmployeeCreationDTO']
type Status = components['schemas']['RegistrationStatus']
const TONE: Record<Status, string> = { Pending: 'in_progress', Approved: 'completed', Rejected: 'cancelled' }

export function Applications() {
  const page = usePage()
  const [params, setParams] = useSearchParams()
  const requested = params.get('status') ?? ''
  const status = (requested in TONE ? requested : 'Pending') as Status
  const { places } = useDepartments()
  const [open, setOpen] = useState<{ kind: 'approve' | 'reject'; application: Application } | null>(null)
  const list = useQuery({ queryKey: ['registrations', status, page], queryFn: () => data(api.GET('/admin/registrations', { params: { query: { status, page, size: 20 } } })) })

  return (
    <section aria-labelledby="applications">
      <div className="title-row"><h2 id="applications">Applications</h2></div>
      <div className="filters">
        <SelectField label="Status" value={status} onChange={(e) => setParams({ status: e.target.value })}>
          {Object.keys(TONE).map((s) => <option key={s}>{s}</option>)}
        </SelectField>
      </div>
      <ErrorNote error={list.error} onRetry={() => void list.refetch()} />
      {list.isPending && <Loading />}
      {list.data?.totalElements === 0 && <p>{status === 'Pending' ? 'Nobody is waiting for a decision.' : 'There is none with this status.'}</p>}
      <ul className="item-list" aria-label="Applications">
        {list.data?.content?.map((a) => {
          const place = places.find((p) => placeKey(p) === placeKey({ workspaceId: a.workspaceId, deptId: a.departmentId }))
          return (
            <li key={a.registrationUUID} className="item-row">
              <span className={`status tone-${a.status ? TONE[a.status] : 'cancelled'}`}>{a.status}</span>
              <div>
                <strong>{a.firstName} {a.lastName}</strong>
                <span>{[a.workEmail, a.phoneNumber, a.experience != null && `${a.experience} years of experience`].filter(Boolean).join(', ')}</span>
              </div>
              <span className="when">{place ? `${place.deptName}, ${place.workspaceName}` : a.departmentId}</span>
              {a.status === 'Pending' && (
                <div className="row-actions">
                  <button type="button" onClick={() => setOpen({ kind: 'approve', application: a })}>Approve</button>
                  <button type="button" className="button-quiet" onClick={() => setOpen({ kind: 'reject', application: a })}>Reject</button>
                </div>
              )}
            </li>
          )
        })}
      </ul>
      {list.data && <Pager data={list.data} />}
      {open?.kind === 'approve' && <Approve application={open.application} onClose={() => setOpen(null)} />}
      {open?.kind === 'reject' && <Reject application={open.application} onClose={() => setOpen(null)} />}
    </section>
  )
}

function Approve({ application: a, onClose }: { application: Application; onClose: () => void }) {
  const me = useMe().data
  const { places, error } = useDepartments()
  const roles = rolesToGive(me?.role)
  const workspaces = useWorkspaces(me?.role === 'Super-Admin')
  const [role, setRole] = useState<SystemRole>('Staff')
  const [place, setPlace] = useState(placeKey({ workspaceId: a.workspaceId, deptId: a.departmentId }))
  const [created, setCreated] = useState<Created | null>(null)
  const approve = useChange(() => {
    const [workspaceId, departmentId = ''] = place.split(':')
    return data(api.POST('/admin/approve/{registrationUUID}', { params: { path: { registrationUUID: a.registrationUUID! } }, body: { role, departmentId, workspaceId: Number(workspaceId) } }))
  }, setCreated)
  const firstAdmin = workspaces.data?.find((w) => String(w.workspaceId) === place.split(':')[0])?.activeAdmins === 0
  const submit = (event: FormEvent) => { event.preventDefault(); approve.mutate(undefined) }

  if (created) {
    return (
      <TemporaryPassword title={`${a.firstName} ${a.lastName} is now an employee`} empId={created.empId} workEmail={created.workEmail} password={created.password} onClose={onClose}>
        Give these details to the new employee in person or by phone. <strong>The temporary password is shown only now.</strong> They choose their own at the first sign-in.
      </TemporaryPassword>
    )
  }
  return (
    <Dialog title={`Approve ${a.firstName} ${a.lastName}`} onClose={onClose}>
      <form onSubmit={submit}>
        <ErrorNote error={approve.error ?? error} />
        <SelectField label="Role" value={role} onChange={(e) => setRole(e.target.value as SystemRole)} hint={roles.length === 1 ? 'You can approve Staff. Other roles need a Super-Admin.' : undefined}>
          {roles.map((r) => <option key={r}>{r}</option>)}
        </SelectField>
        <SelectField label="Department" required value={place} onChange={(e) => setPlace(e.target.value)}>
          {!places.some((p) => placeKey(p) === place) && <option value={place}>{a.departmentId}</option>}
          {places.map((p) => <option key={placeKey(p)} value={placeKey(p)}>{p.deptName}, {p.workspaceName}</option>)}
        </SelectField>
        {firstAdmin && <p className="note">This workspace has no Admin yet. Approve the first one as Admin: they also become the head of the department.</p>}
        <div className="actions">
          <button type="submit" disabled={approve.isPending}>{approve.isPending ? 'Saving…' : 'Approve'}</button>
          <button type="button" className="button-quiet" onClick={onClose}>Cancel</button>
        </div>
      </form>
    </Dialog>
  )
}

function Reject({ application: a, onClose }: { application: Application; onClose: () => void }) {
  const reject = useChange(() => api.POST('/admin/reject/{registrationUUID}', { params: { path: { registrationUUID: a.registrationUUID! } }, parseAs: 'text' }), onClose)
  return (
    <Dialog title={`Reject ${a.firstName} ${a.lastName}?`} onClose={onClose}>
      <ErrorNote error={reject.error} />
      <p>The decision is final. They can register again.</p>
      <div className="actions">
        <button type="button" disabled={reject.isPending} onClick={() => reject.mutate(undefined)}>Reject application</button>
        <button type="button" className="button-quiet" onClick={onClose}>Not now</button>
      </div>
    </Dialog>
  )
}
