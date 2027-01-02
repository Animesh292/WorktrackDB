import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router'
import { api, data } from '../../api/client'
import { ApiError } from '../../api/errors'
import { Dialog, ErrorNote, Field } from '../../components/ui'
import { useChange } from '../../work/project'
import type { Workspace } from './useWorkspaces'

/** Creates a workspace, or edits the given one. */
export function WorkspaceForm({ workspace: w, onClose }: { workspace?: Workspace; onClose: () => void }) {
  const go = useNavigate()
  const [form, setForm] = useState({
    workspaceName: w?.workspaceName ?? '', city: w?.city ?? '', state: w?.state ?? '', country: w?.country ?? '', address: w?.address ?? '', headquartersName: w?.headquartersName ?? '',
  })
  const save = useChange(
    () => data(w ? api.PUT('/admin/workspaces/{workspaceId}', { params: { path: { workspaceId: w.workspaceId! } }, body: form }) : api.POST('/admin/workspaces', { body: form })),
    (saved) => { onClose(); if (!w) void go(`/workspaces/${saved.workspaceId}`) },
  )
  const errors = save.error instanceof ApiError ? save.error.fieldErrors : {}
  const bind = (name: keyof typeof form) => ({ maxLength: 255, value: form[name], error: errors[name], onChange: (e: { target: { value: string } }) => setForm((old) => ({ ...old, [name]: e.target.value })) })
  const submit = (event: FormEvent) => { event.preventDefault(); save.mutate(undefined) }
  return (
    <Dialog title={w ? 'Edit workspace' : 'New workspace'} onClose={onClose}>
      <form onSubmit={submit}>
        <ErrorNote error={save.error} />
        <Field label="Name" required autoFocus placeholder="Pune office" {...bind('workspaceName')} />
        <div className="grid">
          <Field label="City (optional)" {...bind('city')} />
          <Field label="State (optional)" {...bind('state')} />
          <Field label="Country (optional)" {...bind('country')} />
          <Field label="Headquarters (optional)" {...bind('headquartersName')} />
        </div>
        <Field label="Address (optional)" {...bind('address')} />
        <div className="actions">
          <button type="submit" disabled={save.isPending}>{save.isPending ? 'Saving…' : w ? 'Save' : 'Create workspace'}</button>
          <button type="button" className="button-quiet" onClick={onClose}>Cancel</button>
        </div>
      </form>
    </Dialog>
  )
}
