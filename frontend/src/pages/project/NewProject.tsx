import { useState, type FormEvent } from 'react'
import { useQuery } from '@tanstack/react-query'
import { useNavigate } from 'react-router'
import { api, data } from '../../api/client'
import { ApiError } from '../../api/errors'
import { useMe } from '../../auth/useMe'
import { ErrorNote, Field, SelectField, TextField } from '../../components/ui'
import { endOf, longDate } from '../../work/dates'
import { useChange } from '../../work/project'
import { localToday } from '../../work/sprint'
import { useProjectKey } from './useProjectKey'

const LENGTHS = [{ label: '2 weeks', days: 14 }, { label: '1 month', months: 1 }, { label: '3 months', months: 3 }, { label: '6 months', months: 6 }]

export function NewProject({ onClose }: { onClose: () => void }) {
  const me = useMe().data
  const navigate = useNavigate()
  const everywhere = me?.role === 'Super-Admin'
  const own = me?.departments ?? []
  const [form, setForm] = useState({
    name: '', description: '', startDate: '', targetEndDate: '',
    workspaceId: everywhere ? '' : String(own[0]?.workspaceId ?? ''), deptId: everywhere ? '' : own[0]?.deptId ?? '',
  })
  const workspaceId = Number(form.workspaceId)
  const workspaces = useQuery({ queryKey: ['active-workspaces'], queryFn: () => data(api.GET('/workspaces/active')), enabled: everywhere })
  const departments = useQuery({
    queryKey: ['active-departments', workspaceId],
    queryFn: () => data(api.GET('/workspace/{workspaceId}/departments', { params: { path: { workspaceId } } })),
    enabled: everywhere && workspaceId > 0,
  })
  const key = useProjectKey(form.name, workspaceId, form.deptId)
  const save = useChange(
    () => data(api.POST('/projects', {
      body: {
        name: form.name.trim(), projectKey: key.value, description: form.description, workspaceId, deptId: form.deptId,
        startDate: form.startDate || undefined, targetEndDate: form.targetEndDate || undefined,
      },
    })),
    (saved) => { onClose(); void navigate(`/projects/${saved.projectId}`) },
  )
  const fields = save.error instanceof ApiError ? save.error.fieldErrors : {}
  const set = (values: Partial<typeof form>) => setForm((old) => ({ ...old, ...values }))
  const bind = (name: keyof typeof form) => ({ value: form[name], error: fields[name], onChange: (e: { target: { value: string } }) => set({ [name]: e.target.value }) })
  const submit = (event: FormEvent) => { event.preventDefault(); if (key.ready) save.mutate(undefined) }

  const mine = own.find((d) => d.workspaceId === workspaceId && d.deptId === form.deptId)
  const department = mine?.deptName ?? departments.data?.find((d) => d.departmentId === form.deptId)?.departmantName
  const workspace = mine?.workspaceName ?? workspaces.data?.find((w) => w.workspaceId === workspaceId)?.workspaceName
  const keyHint = key.own
    ? key.free ? `${key.value} is free.` : 'Letters, digits, - and _'
    : !form.name.trim() ? 'Made from the name. You can change it.' : !key.placed ? 'Made from the name. Choose the department to check that it is free.' : key.free ? 'Made from the name, and free in this department.' : 'Checking…'

  return (
    <form className="new-project" onSubmit={submit}>
      <div className="steps">
        <ErrorNote error={save.error ?? workspaces.error ?? departments.error} />
        <fieldset>
          <legend><span aria-hidden="true">1</span>What is it?</legend>
          <Field label="Name" required maxLength={255} placeholder="Website relaunch" autoFocus {...bind('name')} />
          <div className="key-field">
            <Field label="Key" required maxLength={50} pattern="[A-Za-z0-9_\-]+" title="Letters, digits, - and _" value={key.value} onChange={(e) => key.type(e.target.value)}
              hint={keyHint} error={key.takenBy ? `${key.value} is already used in this department.` : fields.projectKey} />
            {key.takenBy && <button type="button" className="button-text" onClick={() => key.type(key.takenBy!)}>Use {key.takenBy}</button>}
            {key.own && !key.takenBy && <button type="button" className="button-text" onClick={key.follow}>Make it from the name</button>}
          </div>
          <TextField label="Description (optional)" maxLength={2000} rows={3} placeholder="What should be true when this project is finished?" {...bind('description')} />
        </fieldset>
        <fieldset>
          <legend><span aria-hidden="true">2</span>Where does it belong?</legend>
          <div className="grid">
            {everywhere ? (
              <>
                <SelectField label="Workspace" required {...bind('workspaceId')} onChange={(e) => set({ workspaceId: e.target.value, deptId: '' })}>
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
                onChange={(e) => { const [w = '', d = ''] = e.target.value.split(':'); set({ workspaceId: w, deptId: d }) }}>
                {own.map((d) => <option key={`${d.workspaceId}:${d.deptId}`} value={`${d.workspaceId}:${d.deptId}`}>{d.deptName}, {d.workspaceName}</option>)}
              </SelectField>
            )}
          </div>
        </fieldset>
        <fieldset>
          <legend><span aria-hidden="true">3</span>When should it happen?</legend>
          <div className="grid">
            <Field label="Start date (optional)" type="date" {...bind('startDate')} />
            <Field label="Target end date (optional)" type="date" min={form.startDate || undefined} {...bind('targetEndDate')} />
          </div>
          <div className="chips" role="group" aria-label="Length of the project">
            {LENGTHS.map((length) => {
              const start = form.startDate || localToday()
              const end = endOf(start, length)
              return <button key={length.label} type="button" aria-pressed={Boolean(form.startDate) && form.targetEndDate === end} onClick={() => set({ startDate: start, targetEndDate: end })}>{length.label}</button>
            })}
          </div>
        </fieldset>
      </div>
      <aside className="preview" aria-label="Preview">
        <p className="preview-place">{[key.value, department, workspace].filter(Boolean).join(', ') || 'Preview'}</p>
        <p className="preview-name">{form.name.trim() || 'Your project'}</p>
        <p><span className="status tone-backlog">Draft</span></p>
        <p className="preview-dates">
          {form.startDate || form.targetEndDate
            ? <>{form.startDate ? longDate(form.startDate) : 'Open start'}<span className="preview-rail" aria-hidden="true" />{form.targetEndDate ? longDate(form.targetEndDate) : 'Open end'}</>
            : 'No dates yet'}
        </p>
        <p className="preview-note">Its work items will be numbered</p>
        <ul aria-hidden="true">{[1, 2, 3].map((n) => <li key={n}><b>{key.value || 'KEY'}-{n}</b><i /></li>)}</ul>
        <p className="preview-note">It starts as a draft with you as its owner. Nobody is notified until you add members.</p>
      </aside>
      <div className="actions">
        <button type="submit" disabled={save.isPending || !key.ready}>{save.isPending ? 'Creating…' : 'Create project'}</button>
        <button type="button" className="button-quiet" onClick={onClose}>Cancel</button>
      </div>
    </form>
  )
}
