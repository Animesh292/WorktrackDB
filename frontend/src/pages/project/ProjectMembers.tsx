import { useState, type FormEvent } from 'react'
import { useQuery } from '@tanstack/react-query'
import { api, data } from '../../api/client'
import type { components } from '../../api/schema'
import { ApiError } from '../../api/errors'
import { useMe } from '../../auth/useMe'
import { Dialog, ErrorNote, Field, Intro, Loading, Pager, SelectField, usePage } from '../../components/ui'
import { nameAndId, useNames } from '../../work/names'
import { ROLE_LABEL, ROLES, useChange, useProject, type ProjectRole } from '../../work/project'

type Member = components['schemas']['ProjectMemberResponseDTO']
type Open = { kind: 'add' } | { kind: 'role' | 'remove' | 'transfer'; member: Member } | null

export function ProjectMembers() {
  const { projectId, can, permissions } = useProject()
  const me = useMe().data
  const names = useNames(projectId)
  const page = usePage()
  const [open, setOpen] = useState<Open>(null)
  const members = useQuery({
    queryKey: ['project', projectId, 'members', page],
    queryFn: () => data(api.GET('/projects/{projectId}/members', { params: { path: { projectId }, query: { page, size: 20 } } })),
  })
  const manage = can('MANAGE_MEMBERS')
  const manageOwners = Boolean(permissions.canManageOwners) && !permissions.readOnly
  const close = () => setOpen(null)

  return (
    <section aria-labelledby="members">
      <div className="title-row">
        <h2 id="members">Members</h2>
        {manage && <button type="button" onClick={() => setOpen({ kind: 'add' })}>Add a member</button>}
      </div>
      <Intro>Everyone who works on this project. The role decides what a person can do here: owners and managers plan and review, contributors work on the items assigned to them, and viewers only read and comment.</Intro>
      <ErrorNote error={members.error} onRetry={() => void members.refetch()} />
      {members.isPending && <Loading />}
      {members.data?.content?.length === 0 && <p>This project has no members.</p>}
      <ul className="members">
        {members.data?.content?.map((member) => {
          const owner = member.role === 'OWNER'
          const editable = owner ? manageOwners : manage
          return (
            <li key={member.id}>
              <div><strong>{names.of(member.empId)}{member.empId === me?.empId && ' (you)'}</strong><span>{member.role && ROLE_LABEL[member.role]}, {member.empId}</span></div>
              {editable && (
                <div className="actions">
                  {owner && <button type="button" className="button-quiet" onClick={() => setOpen({ kind: 'transfer', member })}>Transfer ownership</button>}
                  <button type="button" className="button-quiet" onClick={() => setOpen({ kind: 'role', member })}>Change role</button>
                  <button type="button" className="button-quiet" onClick={() => setOpen({ kind: 'remove', member })}>Remove</button>
                </div>
              )}
            </li>
          )
        })}
      </ul>
      {members.data && <Pager data={members.data} />}
      {open?.kind === 'add' && <AddMember owners={manageOwners} onClose={close} />}
      {open?.kind === 'role' && <ChangeRole member={open.member} owners={manageOwners} onClose={close} />}
      {open?.kind === 'remove' && <RemoveMember member={open.member} onClose={close} />}
      {open?.kind === 'transfer' && <TransferOwnership member={open.member} onClose={close} />}
    </section>
  )
}

function RoleSelect({ value, onChange, owners, label = 'Role' }: { value: ProjectRole; onChange: (role: ProjectRole) => void; owners: boolean; label?: string }) {
  return (
    <SelectField label={label} value={value} onChange={(e) => onChange(e.target.value as ProjectRole)}>
      {ROLES.filter((role) => owners || role !== 'OWNER').map((role) => <option key={role} value={role}>{ROLE_LABEL[role]}</option>)}
    </SelectField>
  )
}

/** Only administrators may list a department, so others type the employee id. */
function useColleagues() {
  const { project } = useProject()
  const me = useMe().data
  return useQuery({
    queryKey: ['dashboard', 'department', project.workspaceId, project.deptId, 'employees'],
    queryFn: () => data(api.GET('/dashboards/department/{workspaceId}/{deptId}/employees', { params: { path: { workspaceId: project.workspaceId!, deptId: project.deptId! }, query: { size: 100 } } })),
    enabled: me?.role !== 'Staff',
  }).data?.content?.filter((e) => e.employeeStatus === 'Active') ?? []
}

function AddMember({ owners, onClose }: { owners: boolean; onClose: () => void }) {
  const { projectId } = useProject()
  const colleagues = useColleagues()
  const [empId, setEmpId] = useState('')
  const [role, setRole] = useState<ProjectRole>('CONTRIBUTOR')
  const add = useChange(() => data(api.POST('/projects/{projectId}/members', { params: { path: { projectId } }, body: { empId: empId.trim(), role } })), onClose)
  const submit = (event: FormEvent) => { event.preventDefault(); add.mutate(undefined) }
  return (
    <Dialog title="Add a member" onClose={onClose}>
      <form onSubmit={submit}>
        <ErrorNote error={add.error} />
        <Field label="Employee id" required placeholder="EM000123" list="colleagues" autoComplete="off" error={add.error instanceof ApiError ? add.error.fieldErrors.empId : undefined} value={empId} onChange={(e) => setEmpId(e.target.value)} />
        <datalist id="colleagues">{colleagues.map((c) => <option key={c.empId} value={c.empId}>{nameAndId(c)}, {c.role}</option>)}</datalist>
        <RoleSelect value={role} onChange={setRole} owners={owners} />
        <Buttons action="Add" pending={add.isPending} onClose={onClose} />
      </form>
    </Dialog>
  )
}

function ChangeRole({ member, owners, onClose }: { member: Member; owners: boolean; onClose: () => void }) {
  const { projectId } = useProject()
  const names = useNames(projectId)
  const [role, setRole] = useState<ProjectRole>(member.role ?? 'VIEWER')
  const change = useChange(() => data(api.PUT('/projects/{projectId}/members/{memberId}/role', { params: { path: { projectId, memberId: member.id! } }, body: { role } })), onClose)
  const submit = (event: FormEvent) => { event.preventDefault(); change.mutate(undefined) }
  return (
    <Dialog title={`Change the role of ${names.withId(member.empId)}`} onClose={onClose}>
      <form onSubmit={submit}>
        <ErrorNote error={change.error} />
        <RoleSelect value={role} onChange={setRole} owners={owners} />
        {role === 'VIEWER' && member.role !== 'VIEWER' && <p className="note">A viewer cannot work on items. Their open items become unassigned.</p>}
        <Buttons action="Change role" pending={change.isPending} disabled={role === member.role} onClose={onClose} />
      </form>
    </Dialog>
  )
}

function RemoveMember({ member, onClose }: { member: Member; onClose: () => void }) {
  const { projectId } = useProject()
  const names = useNames(projectId)
  const remove = useChange(() => data(api.DELETE('/projects/{projectId}/members/{memberId}', { params: { path: { projectId, memberId: member.id! } } })), onClose)
  const submit = (event: FormEvent) => { event.preventDefault(); remove.mutate(undefined) }
  return (
    <Dialog title={`Remove ${names.withId(member.empId)} from the project?`} onClose={onClose}>
      <form onSubmit={submit}>
        <ErrorNote error={remove.error} />
        <p>Their open items become unassigned. Finished work stays in their name, and they can be added again.</p>
        <Buttons action="Remove" pending={remove.isPending} onClose={onClose} />
      </form>
    </Dialog>
  )
}

function TransferOwnership({ member, onClose }: { member: Member; onClose: () => void }) {
  const { projectId } = useProject()
  const names = useNames(projectId)
  const [next, setNext] = useState('')
  const [after, setAfter] = useState<'MANAGER' | 'CONTRIBUTOR' | 'VIEWER'>('MANAGER')
  const members = useQuery({
    queryKey: ['project', projectId, 'members', 'all'],
    queryFn: () => data(api.GET('/projects/{projectId}/members', { params: { path: { projectId }, query: { size: 100 } } })),
  })
  const transfer = useChange(
    () => data(api.POST('/projects/{projectId}/members/transfer-ownership', { params: { path: { projectId } }, body: { newOwnerEmpId: next, currentOwnerEmpId: member.empId, previousOwnerRole: after } })),
    onClose,
  )
  const submit = (event: FormEvent) => { event.preventDefault(); transfer.mutate(undefined) }
  return (
    <Dialog title={`Transfer the ownership of ${names.withId(member.empId)}`} onClose={onClose}>
      <form onSubmit={submit}>
        <ErrorNote error={transfer.error ?? members.error} />
        <SelectField label="New owner" required value={next} onChange={(e) => setNext(e.target.value)}>
          <option value="">Choose a member</option>
          {members.data?.content?.filter((m) => m.role !== 'OWNER').map((m) => <option key={m.id} value={m.empId}>{names.withId(m.empId)}, {m.role && ROLE_LABEL[m.role]}</option>)}
        </SelectField>
        <RoleSelect label={`New role of ${names.of(member.empId)}`} value={after} onChange={(role) => role !== 'OWNER' && setAfter(role)} owners={false} />
        <Buttons action="Transfer" pending={transfer.isPending} onClose={onClose} />
      </form>
    </Dialog>
  )
}

function Buttons({ action, pending, disabled, onClose }: { action: string; pending: boolean; disabled?: boolean; onClose: () => void }) {
  return (
    <div className="actions">
      <button type="submit" disabled={pending || disabled}>{pending ? 'Saving…' : action}</button>
      <button type="button" className="button-quiet" onClick={onClose}>Cancel</button>
    </div>
  )
}
