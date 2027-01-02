import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router'
import { api, data } from '../../api/client'
import { ApiError } from '../../api/errors'
import { ErrorNote, Field, TextField } from '../../components/ui'
import { useChange, useProject } from '../../work/project'
import type { Sprint } from '../../work/sprint'

export function SprintForm({ sprint, stay, onClose }: { sprint?: Sprint; stay?: boolean; onClose: () => void }) {
  const { projectId } = useProject()
  const navigate = useNavigate()
  const [before] = useState({ name: sprint?.name ?? '', goal: sprint?.goal ?? '', startDate: sprint?.startDate ?? '', endDate: sprint?.endDate ?? '' })
  const [form, setForm] = useState(before)
  const save = useChange(
    () => {
      const body = { ...form, name: form.name.trim() }
      if (!sprint) return data(api.POST('/projects/{projectId}/sprints', { params: { path: { projectId } }, body }))
      // Only what was changed, so that somebody else's change to another field is kept
      const changed = Object.fromEntries(Object.entries(body).filter(([key, value]) => value !== before[key as keyof typeof before]))
      return data(api.PUT('/projects/{projectId}/sprints/{sprintId}', { params: { path: { projectId, sprintId: sprint.id! } }, body: changed }))
    },
    (saved) => {
      onClose()
      if (!sprint && !stay) void navigate(`/projects/${projectId}/sprints/${saved.id}`)
    },
  )
  const fields = save.error instanceof ApiError ? save.error.fieldErrors : {}
  const bind = (name: keyof typeof form) => ({
    value: form[name],
    error: fields[name],
    onChange: (e: { target: { value: string } }) => setForm((old) => ({ ...old, [name]: e.target.value })),
  })
  const submit = (event: FormEvent) => { event.preventDefault(); save.mutate(undefined) }

  return (
    <form onSubmit={submit}>
      <ErrorNote error={save.error} />
      <Field label="Name" required maxLength={100} {...bind('name')} />
      <TextField label="Goal (optional)" maxLength={16000} hint="What is true at the end that is not true today" {...bind('goal')} />
      <div className="grid">
        <Field label="First day" type="date" required {...bind('startDate')} />
        <Field label="Last day" type="date" required min={form.startDate || undefined} {...bind('endDate')} />
      </div>
      <div className="actions">
        <button type="submit" disabled={save.isPending}>{save.isPending ? 'Saving…' : sprint ? 'Save' : 'Create sprint'}</button>
        <button type="button" className="button-quiet" onClick={onClose}>Cancel</button>
      </div>
    </form>
  )
}
