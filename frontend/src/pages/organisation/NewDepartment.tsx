import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router'
import { api, data } from '../../api/client'
import { ApiError } from '../../api/errors'
import { Dialog, ErrorNote, Field, SelectField } from '../../components/ui'
import { codeFrom, isActive } from '../../work/organisation'
import { useChange } from '../../work/project'
import { useAllDepartments } from '../people/useDepartments'
import { useWorkspaces } from './useWorkspaces'

export type Settings = { deptName: string; capacity: string; budget: string }
export const settingsBody = (s: Settings) => ({ deptName: s.deptName, capacity: Number(s.capacity), budget: s.budget ? Number(s.budget) : undefined })

/** The fields that a new and an existing department share. */
export function SettingsFields({ value, onChange, error, people = 1 }: { value: Settings; onChange: (value: Settings) => void; error: unknown; people?: number }) {
  const errors = error instanceof ApiError ? error.fieldErrors : {}
  const bind = (name: keyof Settings) => ({ value: value[name], error: errors[name] ?? errors[`settings.${name}`], onChange: (e: { target: { value: string } }) => onChange({ ...value, [name]: e.target.value }) })
  return (
    <>
      <Field label="Name" required maxLength={255} autoFocus placeholder="Quality" {...bind('deptName')} />
      <div className="grid">
        <Field label="Places" type="number" required min={Math.max(1, people)} max={100000} step={1} placeholder="20" {...bind('capacity')} hint="Most people it can have" />
        <Field label="Budget (optional)" type="number" min={0} max={9999999999.99} step="0.01" {...bind('budget')} />
      </div>
    </>
  )
}

export function NewDepartment({ workspaceId, onClose }: { workspaceId?: number; onClose: () => void }) {
  const go = useNavigate()
  const workspaces = useWorkspaces()
  const departments = useAllDepartments()
  const active = workspaces.data?.filter(isActive) ?? []
  const [chosen, setChosen] = useState(workspaceId ? String(workspaceId) : '')
  const [typed, setTyped] = useState<string | null>(null)
  const [settings, setSettings] = useState<Settings>({ deptName: '', capacity: '', budget: '' })
  const workspace = chosen || String(active[0]?.workspaceId ?? '')
  const taken = departments.data?.filter((d) => String(d.workspaceId) === workspace).map((d) => d.deptId ?? '') ?? []
  const code = typed ?? codeFrom(settings.deptName, taken)
  const create = useChange(() => data(api.POST('/admin/workspaces/{workspaceId}/departments', { params: { path: { workspaceId: Number(workspace) } }, body: { deptId: code, settings: settingsBody(settings) } })),
    () => { onClose(); void go(`/departments/${workspace}/${code}`) })
  const submit = (event: FormEvent) => { event.preventDefault(); create.mutate(undefined) }
  return (
    <Dialog title="New department" onClose={onClose}>
      <form onSubmit={submit}>
        <ErrorNote error={create.error ?? workspaces.error} />
        <SettingsFields value={settings} onChange={setSettings} error={create.error} />
        <div className="grid">
          <SelectField label="Workspace" required value={workspace} onChange={(e) => setChosen(e.target.value)}>
            {active.map((w) => <option key={w.workspaceId} value={w.workspaceId}>{w.workspaceName}</option>)}
          </SelectField>
          <Field label="Code" required maxLength={5} pattern="[A-Z0-9]{1,5}" title="1 to 5 letters or digits" autoComplete="off" value={code}
            error={taken.includes(code) ? `${code} is already used in this workspace.` : undefined} hint="Made from the name. Permanent." onChange={(e) => setTyped(e.target.value.toUpperCase())} />
        </div>
        <div className="actions">
          <button type="submit" disabled={create.isPending || !workspace || taken.includes(code)}>{create.isPending ? 'Saving…' : 'Create department'}</button>
          <button type="button" className="button-quiet" onClick={onClose}>Cancel</button>
        </div>
      </form>
    </Dialog>
  )
}
