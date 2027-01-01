import { useState, type FormEvent } from 'react'
import { useQuery } from '@tanstack/react-query'
import { useNavigate } from 'react-router'
import { api, data } from '../../api/client'
import { ApiError } from '../../api/errors'
import { useMe } from '../../auth/useMe'
import { ErrorNote, Field, SelectField, TextField } from '../../components/ui'
import { useChange, type Project } from '../../work/project'

/** Creates a project, or edits the given one. The key and the department cannot change later. */
export function ProjectForm({ project, onClose }: { project?: Project; onClose: () => void }) {
  const me = useMe().data
  const navigate = useNavigate()
  const everywhere = me?.role === 'Super-Admin'
  const own = me?.departments ?? []
  const [form, setForm] = useState({
    name: project?.name ?? '', projectKey: '', description: project?.description ?? '', startDate: project?.startDate ?? '', targetEndDate: project?.targetEndDate ?? '',
    workspaceId: everywhere ? '' : String(own[0]?.workspaceId ?? ''), deptId: everywhere ? '' : own[0]?.deptId ?? '',
  })
  const workspaceId = Number(form.workspaceId)
  const workspaces = useQuery({ queryKey: ['active-workspaces'], queryFn: () => data(api.GET('/workspaces/active')), enabled: everywhere && !project })
  const departments = useQuery({
    queryKey: ['active-departments', workspaceId],
    queryFn: () => data(api.GET('/workspace/{workspaceId}/departments', { params: { path: { workspaceId } } })),
    enabled: everywhere && !project && workspaceId > 0,
  })

  const save = useChange(
    () => {
      const details = { name: form.name.trim(), description: form.description, startDate: form.startDate || undefined, targetEndDate: form.targetEndDate || undefined }
      return project
        ? data(api.PUT('/projects/{projectId}', { params: { path: { projectId: project.projectId! } }, body: details }))
        : data(api.POST('/projects', { body: { ...details, projectKey: form.projectKey.trim().toUpperCase(), workspaceId, deptId: form.deptId } }))
    },
    (saved) => {
      onClose()
      if (!project) void navigate(`/projects/${saved.projectId}`)
    },
  )
  const fields = save.error instanceof ApiError ? save.error.fieldErrors : {}
  const bind = (name: keyof typeof form) => ({
    value: form[name],
    error: fields[name],
    onChange: (e: { target: { value: string } }) => setForm((old) => ({ ...old, [name]: e.target.value })),
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    save.mutate(undefined)
  }

  return (
    <form onSubmit={submit}>
      <ErrorNote error={save.error ?? workspaces.error ?? departments.error} />
      <Field label="Name" required maxLength={255} {...bind('name')} />
      {!project && (
        <>
          <Field label="Key" required maxLength={50} pattern="[A-Za-z0-9_\-]+" title="Letters, digits, - and _" hint="Short, such as APP. Work items are numbered APP-1, APP-2. It cannot be changed later." {...bind('projectKey')} />
          <div className="grid">
            {everywhere ? (
              <>
                <SelectField label="Workspace" required {...bind('workspaceId')} onChange={(e) => setForm((old) => ({ ...old, workspaceId: e.target.value, deptId: '' }))}>
                  <option value="">Choose a workspace</option>
                  {workspaces.data?.map((w) => <option key={w.workspaceId} value={w.workspaceId}>{w.workspaceName}</option>)}
                </SelectField>
                <SelectField label="Department" required disabled={!departments.data} {...bind('deptId')}>
                  <option value="">Choose a department</option>
                  {departments.data?.map((d) => <option key={d.departmentId} value={d.departmentId}>{d.departmantName}</option>)}
                </SelectField>
              </>
            ) : (
              <SelectField label="Department" required error={fields.deptId} value={`${form.workspaceId}:${form.deptId}`}
                onChange={(e) => { const [w = '', d = ''] = e.target.value.split(':'); setForm((old) => ({ ...old, workspaceId: w, deptId: d })) }}>
                {own.map((d) => <option key={`${d.workspaceId}:${d.deptId}`} value={`${d.workspaceId}:${d.deptId}`}>{d.deptName}, {d.workspaceName}</option>)}
              </SelectField>
            )}
          </div>
        </>
      )}
      <TextField label="Description (optional)" maxLength={2000} {...bind('description')} />
      <div className="grid">
        {/* The API can change a date of a project, but cannot remove one */}
        <Field label={project?.startDate ? 'Start date' : 'Start date (optional)'} type="date" required={Boolean(project?.startDate)} {...bind('startDate')} />
        <Field label={project?.targetEndDate ? 'Target end date' : 'Target end date (optional)'} type="date" min={form.startDate || undefined} required={Boolean(project?.targetEndDate)} {...bind('targetEndDate')} />
      </div>
      <div className="actions">
        <button type="submit" disabled={save.isPending}>{save.isPending ? 'Saving…' : project ? 'Save' : 'Create project'}</button>
        <button type="button" className="button-quiet" onClick={onClose}>Cancel</button>
      </div>
    </form>
  )
}
