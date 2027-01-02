import { useState, type FormEvent } from 'react'
import { api, data } from '../../api/client'
import { ApiError } from '../../api/errors'
import { ErrorNote, Field, TextField } from '../../components/ui'
import { useChange, type Project } from '../../work/project'

/** Edits the details of a project. The key and the department cannot change. */
export function ProjectForm({ project, onClose }: { project: Project; onClose: () => void }) {
  const [form, setForm] = useState({ name: project.name ?? '', description: project.description ?? '', startDate: project.startDate ?? '', targetEndDate: project.targetEndDate ?? '' })
  const save = useChange(
    () => data(api.PUT('/projects/{projectId}', {
      params: { path: { projectId: project.projectId! } },
      body: { name: form.name.trim(), description: form.description, startDate: form.startDate || undefined, targetEndDate: form.targetEndDate || undefined },
    })),
    onClose,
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
      <Field label="Name" required maxLength={255} {...bind('name')} />
      <TextField label="Description (optional)" maxLength={2000} {...bind('description')} />
      <div className="grid">
        {/* The API can change a date of a project, but cannot remove one */}
        <Field label={project.startDate ? 'Start date' : 'Start date (optional)'} type="date" required={Boolean(project.startDate)} {...bind('startDate')} />
        <Field label={project.targetEndDate ? 'Target end date' : 'Target end date (optional)'} type="date" min={form.startDate || undefined} required={Boolean(project.targetEndDate)} {...bind('targetEndDate')} />
      </div>
      <div className="actions">
        <button type="submit" disabled={save.isPending}>{save.isPending ? 'Saving…' : 'Save'}</button>
        <button type="button" className="button-quiet" onClick={onClose}>Cancel</button>
      </div>
    </form>
  )
}
