import { useState, type FormEvent } from 'react'
import { api, data } from '../../api/client'
import { ApiError } from '../../api/errors'
import { Dialog, ErrorNote, Field, SelectField } from '../../components/ui'
import { isActive } from '../../work/organisation'
import { useChange } from '../../work/project'
import type { components } from '../../api/schema'
import { TemporaryPassword } from '../people/TemporaryPassword'
import type { Department } from '../people/useDepartments'

/** A workspace without an active Admin cannot approve anybody, so its first Admin is added here and becomes the head. */
export function FirstAdmin({ departments, onClose }: { departments: Department[]; onClose: () => void }) {
  const open = departments.filter(isActive)
  const [deptId, setDeptId] = useState(open[0]?.deptId ?? '')
  const [form, setForm] = useState({ firstName: '', lastName: '', workEmail: '' })
  const [created, setCreated] = useState<components['schemas']['EmployeeCreationDTO'] | null>(null)
  const workspaceId = open[0]?.workspaceId ?? 0
  const save = useChange(() => data(api.POST('/admin/workspaces/{workspaceId}/departments/{deptId}/first-admin', { params: { path: { workspaceId, deptId } }, body: form })), setCreated)
  const errors = save.error instanceof ApiError ? save.error.fieldErrors : {}
  const bind = (name: keyof typeof form) => ({ required: true, maxLength: 255, value: form[name], error: errors[name], onChange: (e: { target: { value: string } }) => setForm((old) => ({ ...old, [name]: e.target.value })) })
  const submit = (event: FormEvent) => { event.preventDefault(); save.mutate(undefined) }
  if (created) {
    return (
      <TemporaryPassword title={`${form.firstName} ${form.lastName} is now an Admin`} empId={created.empId} workEmail={created.workEmail} password={created.password} onClose={onClose}>
        Give them these details in person or by phone. <strong>The temporary password is shown only now.</strong> They choose their own at the first sign-in.
      </TemporaryPassword>
    )
  }
  return (
    <Dialog title={`First Admin of ${open[0]?.workspaceName ?? 'this workspace'}`} onClose={onClose}>
      <form onSubmit={submit}>
        <ErrorNote error={save.error} />
        <p>Becomes the head of the department and can approve people.</p>
        <div className="grid">
          <Field label="First name" autoComplete="off" {...bind('firstName')} />
          <Field label="Last name" autoComplete="off" {...bind('lastName')} />
        </div>
        <Field label="Work email" type="email" autoComplete="off" {...bind('workEmail')} />
        <SelectField label="Department" required value={deptId} onChange={(e) => setDeptId(e.target.value)}>
          {open.map((d) => <option key={d.deptId} value={d.deptId}>{d.deptName ?? d.deptId}</option>)}
        </SelectField>
        <div className="actions">
          <button type="submit" disabled={save.isPending}>{save.isPending ? 'Adding…' : 'Add Admin'}</button>
          <button type="button" className="button-quiet" onClick={onClose}>Cancel</button>
        </div>
      </form>
    </Dialog>
  )
}
