import { useState, type FormEvent } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { api, data } from '../../api/client'
import type { components } from '../../api/schema'
import { ApiError } from '../../api/errors'
import { useMe } from '../../auth/useMe'
import { Avatar } from '../../components/Person'
import { Dialog, ErrorNote, Field, Intro, Loading, Pager, SelectField, usePage } from '../../components/ui'
import { nameAndId, personName, useNames } from '../../work/names'
import { ROLE_LABEL, ROLES, useChange, useProject, type ProjectRole } from '../../work/project'
import { loadOf } from '../../work/share'
import { useOpen } from './useOpen'

type Member = components['schemas']['ProjectMemberResponseDTO']
type Open = { kind: 'role' | 'remove' | 'transfer'; member: Member } | null

export function ProjectMembers() {
  const { projectId, can, permissions } = useProject()
  const me = useMe().data
  const names = useNames(projectId)
  const page = usePage()
  const [open, setOpen] = useState<Open>(null)
  const link = useOpen()
  const work = useQuery({
    queryKey: ['work', projectId, 'open-cards'],
    queryFn: () => data(api.GET('/projects/{projectId}/work-items', { params: { path: { projectId }, query: { open: true, size: 100 } } })),
  }).data
  // With more cards than one answer holds, a number would be wrong
  const load = work && (work.totalElements ?? 0) <= 100 ? new Map(loadOf(work.content ?? []).map((l) => [l.empId, l.cards])) : null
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
        <h2 id="members">People</h2>
        {manage && <button type="button" onClick={() => link.open('add')}>Add people</button>}
      </div>
      <Intro>{manage ? 'Add people from the department, set roles, see who has how much to do.' : 'Who is in this project, and who has how much to do.'}</Intro>
      <ErrorNote error={members.error} onRetry={() => void members.refetch()} />
      {members.isPending && <Loading />}
      {members.data?.content?.length === 0 && <p>This project has no members.</p>}
      <ul className={manage || manageOwners ? 'members members-managed' : 'members'}>
        {members.data?.content?.map((member) => {
          const owner = member.role === 'OWNER'
          const editable = owner ? manageOwners : manage
          return (
            <li key={member.id}>
              <div className="member">
                <Avatar name={names.of(member.empId)} />
                <div><strong>{names.of(member.empId)}{member.empId === me?.empId && ' (you)'}</strong><span>{member.empId}</span></div>
              </div>
              <p className="member-role">{member.role && ROLE_LABEL[member.role]}{member.employeeStatus !== 'Active' && <span className="status tone-cancelled">{member.employeeStatus}</span>}</p>
              <div className="member-load">{load && member.role !== 'VIEWER' && <Link to={`/projects/${projectId}/work-items?view=board&assignee=${member.empId}`}>{load.get(member.empId ?? '') ?? 0} open {load.get(member.empId ?? '') === 1 ? 'card' : 'cards'}</Link>}</div>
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
      {link.kind === 'add' && manage && <AddPeople owners={manageOwners} onClose={link.close} />}
      {open?.kind === 'role' && <ChangeRole member={open.member} owners={manageOwners} onClose={close} />}
      {open?.kind === 'remove' && <RemoveMember member={open.member} onClose={close} />}
      {open?.kind === 'transfer' && <TransferOwnership member={open.member} onClose={close} />}
    </section>
  )
}

function RoleSelect({ value, onChange, owners, hint, label = 'Role' }: { hint?: string; value: ProjectRole; onChange: (role: ProjectRole) => void; owners: boolean; label?: string }) {
  return (
    <SelectField label={label} hint={hint} value={value} onChange={(e) => onChange(e.target.value as ProjectRole)}>
      {ROLES.filter((role) => owners || role !== 'OWNER').map((role) => <option key={role} value={role}>{ROLE_LABEL[role]}</option>)}
    </SelectField>
  )
}

const ROLE_HINT: Record<ProjectRole, string> = { OWNER: 'Everything, also owners', MANAGER: 'Plans, assigns and reviews', CONTRIBUTOR: 'Works on assigned cards', VIEWER: 'Reads and comments' }

/** Several people at once from the department of the project. Only administrators may list a department, so others type the employee id. */
function AddPeople({ owners, onClose }: { owners: boolean; onClose: () => void }) {
  const { projectId, project } = useProject()
  const me = useMe().data
  const [chosen, setChosen] = useState<string[]>([])
  const [search, setSearch] = useState('')
  const [empId, setEmpId] = useState('')
  const [role, setRole] = useState<ProjectRole>('CONTRIBUTOR')
  const lists = me?.role !== 'Staff'
  const employees = useQuery({
    queryKey: ['dashboard', 'department', project.workspaceId, project.deptId, 'employees'],
    queryFn: () => data(api.GET('/dashboards/department/{workspaceId}/{deptId}/employees', { params: { path: { workspaceId: project.workspaceId!, deptId: project.deptId! }, query: { size: 100 } } })),
    enabled: lists,
  })
  const members = useQuery({
    queryKey: ['project', projectId, 'members', 'all'],
    queryFn: () => data(api.GET('/projects/{projectId}/members', { params: { path: { projectId }, query: { size: 100 } } })),
  })
  const inside = new Set(members.data?.content?.map((m) => m.empId))
  const free = employees.data?.content?.filter((e) => e.employeeStatus === 'Active' && !inside.has(e.empId)) ?? []
  const shown = free.filter((e) => nameAndId(e).toLowerCase().includes(search.trim().toLowerCase()))
  const typed = !lists || Boolean(employees.error) || (employees.data?.totalElements ?? 0) > 100
  const ids = [...chosen.filter((id) => free.some((e) => e.empId === id)), ...(empId.trim() ? [empId.trim()] : [])]
  // One after the other. Whoever was added before an error leaves the list, so that the rest can be tried again
  const add = useChange(async () => { for (const id of ids) await data(api.POST('/projects/{projectId}/members', { params: { path: { projectId } }, body: { empId: id, role } })) }, onClose)
  const submit = (event: FormEvent) => { event.preventDefault(); add.mutate(undefined) }
  const all = shown.length > 0 && shown.every((e) => chosen.includes(e.empId!))
  return (
    <Dialog title="Add people" onClose={onClose}>
      <form onSubmit={submit}>
        <ErrorNote error={add.error ?? employees.error ?? members.error} />
        {lists && (employees.isPending || members.isPending) && <Loading />}
        {lists && employees.data && members.data && (free.length === 0
          ? <p>Everybody in this department is already here. <Link to="/people">Approve new colleagues</Link></p>
          : (
            <>
              {free.length > 8 && <Field label="Search" type="search" value={search} onChange={(e) => setSearch(e.target.value)} />}
              <fieldset className="choices people-choices">
                <legend>From the department of this project</legend>
                {shown.length > 1 && <label><input type="checkbox" checked={all} onChange={() => setChosen((old) => (all ? old.filter((id) => !shown.some((e) => e.empId === id)) : [...new Set([...old, ...shown.map((e) => e.empId!)])]))} /><span>Everybody ({shown.length})</span></label>}
                {shown.map((e) => (
                  <label key={e.empId}>
                    <input type="checkbox" checked={chosen.includes(e.empId!)} onChange={(event) => setChosen((old) => (event.target.checked ? [...old, e.empId!] : old.filter((id) => id !== e.empId)))} />
                    <Avatar name={personName(e)} />
                    <span>{personName(e)} <small>{e.empId}, {e.openItems ?? 0} open cards in all projects</small></span>
                  </label>
                ))}
                {shown.length === 0 && <p className="hint">Nobody matches.</p>}
              </fieldset>
            </>
          ))}
        {typed && <Field label="Employee id" required={!lists} placeholder="EM000123" autoComplete="off" hint="Of a colleague in the same department" error={add.error instanceof ApiError ? add.error.fieldErrors.empId : undefined} value={empId} onChange={(e) => setEmpId(e.target.value)} />}
        <div className="people-role"><RoleSelect value={role} onChange={setRole} owners={owners} hint={ROLE_HINT[role]} /></div>
        <Buttons action={ids.length > 1 ? `Add ${ids.length} people` : 'Add'} pending={add.isPending} disabled={ids.length === 0} onClose={onClose} />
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
        <RoleSelect value={role} onChange={setRole} owners={owners} hint={ROLE_HINT[role]} />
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
          {members.data?.content?.filter((m) => m.role !== 'OWNER' && m.employeeStatus === 'Active').map((m) => <option key={m.id} value={m.empId}>{names.withId(m.empId)}, {m.role && ROLE_LABEL[m.role]}</option>)}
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
