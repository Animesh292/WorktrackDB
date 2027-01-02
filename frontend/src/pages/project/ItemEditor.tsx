import { useState, type FormEvent } from 'react'
import { useQuery } from '@tanstack/react-query'
import { useNavigate } from 'react-router'
import { api, data } from '../../api/client'
import { ApiError } from '../../api/errors'
import { useMe } from '../../auth/useMe'
import { ErrorNote, Field, SelectField, TextField } from '../../components/ui'
import { changesOf, EMPTY_ITEM, formOf, PARENT_TYPES, PRIORITY_LABEL, TYPE_LABEL, useAssignees, type Item, type ItemForm, type ItemType, type Priority } from '../../work/item'
import { useNames } from '../../work/names'
import { useChange, useProject } from '../../work/project'

/** Creates an item, optionally below a parent, or edits the given one. The type cannot change later. */
export function ItemEditor({ item, parent, onClose }: { item?: Item; parent?: Item; onClose: () => void }) {
  const { projectId, can } = useProject()
  const me = useMe().data
  const names = useNames(projectId)
  const navigate = useNavigate()
  const types = (Object.keys(TYPE_LABEL) as ItemType[]).filter((t) => !parent || (parent.type && PARENT_TYPES[t].includes(parent.type)))
  const [type, setType] = useState<ItemType>(item?.type ?? (types.includes('WORK_ITEM') ? 'WORK_ITEM' : types[0] ?? 'WORK_ITEM'))
  const [before] = useState<ItemForm>(item ? formOf(item) : { ...EMPTY_ITEM, parentId: parent ? String(parent.id) : '' })
  const [form, setForm] = useState(before)
  const [assignee, setAssignee] = useState('')
  const assign = !item && can('ASSIGN_WORK_ITEMS')
  const assignees = useAssignees(projectId, assign)
  const parents = useQuery({
    queryKey: ['work', projectId, 'parents', type],
    queryFn: async () => {
      const pages = await Promise.all(PARENT_TYPES[type].map((t) => data(api.GET('/projects/{projectId}/work-items', { params: { path: { projectId }, query: { type: t, size: 100, sort: 'itemNumber,desc' } } }))))
      return pages.flatMap((p) => p.content ?? []).filter((p) => p.id !== item?.id && (p.status !== 'CANCELLED' || p.id === item?.parentId))
    },
    enabled: !parent && PARENT_TYPES[type].length > 0,
  })

  const save = useChange(
    async () => {
      if (item) return data(api.PUT('/projects/{projectId}/work-items/{itemId}', { params: { path: { projectId, itemId: item.id! } }, body: changesOf(before, { ...form, title: form.title.trim() }) }))
      const filled = changesOf(EMPTY_ITEM, { ...form, title: form.title.trim() })
      return data(api.POST('/projects/{projectId}/work-items', { params: { path: { projectId } }, body: { ...filled, title: form.title.trim(), type, priority: form.priority as Priority, assigneeEmpId: assignee || undefined } }))
    },
    (saved) => {
      onClose()
      if (!item) void navigate(`/projects/${projectId}/work-items/${saved.id}`)
    },
  )
  const fields = save.error instanceof ApiError ? save.error.fieldErrors : {}
  const bind = (name: keyof ItemForm) => ({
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
      <ErrorNote error={save.error ?? parents.error} />
      <Field label="Title" required maxLength={255} {...bind('title')} />
      <div className="grid">
        {!item && (
          <SelectField label="Type" value={type} onChange={(e) => { setType(e.target.value as ItemType); if (!parent) setForm((old) => ({ ...old, parentId: '' })) }}>
            {types.map((t) => <option key={t} value={t}>{TYPE_LABEL[t]}</option>)}
          </SelectField>
        )}
        <SelectField label="Priority" {...bind('priority')}>
          {Object.entries(PRIORITY_LABEL).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
        </SelectField>
        {!parent && PARENT_TYPES[type].length > 0 && (
          <SelectField label="Belongs to (optional)" {...bind('parentId')} hint={`A bigger item: ${PARENT_TYPES[type].map((t) => TYPE_LABEL[t].toLowerCase()).join(', ')}`}>
            <option value="">Nothing</option>
            {item?.parentId && !parents.data?.some((p) => p.id === item.parentId) && <option value={item.parentId}>{item.parentKey} {item.parentTitle}</option>}
            {parents.data?.map((p) => <option key={p.id} value={p.id}>{p.itemKey} {p.title}</option>)}
          </SelectField>
        )}
        {assign && (
          <SelectField label="Assignee (optional)" value={assignee} error={fields.assigneeEmpId} onChange={(e) => setAssignee(e.target.value)}>
            <option value="">Nobody yet</option>
            {assignees.map((a) => <option key={a.empId} value={a.empId}>{names.withId(a.empId)}{a.empId === me?.empId && ' (you)'}, {a.role}</option>)}
          </SelectField>
        )}
        <Field label="Estimate in points (optional)" type="number" min={0} max={2147483647} step={1} {...bind('estimationPoints')} />
        <Field label="Start date (optional)" type="date" {...bind('startDate')} />
        <Field label="Due date (optional)" type="date" min={form.startDate || undefined} {...bind('dueDate')} />
      </div>
      <TextField label="Description (optional)" maxLength={16000} {...bind('description')} />
      <TextField label="Done when (optional)" hint="What must be true before this is complete" maxLength={16000} {...bind('acceptanceCriteria')} />
      <div className="actions">
        <button type="submit" disabled={save.isPending}>{save.isPending ? 'Saving…' : item ? 'Save' : 'Create item'}</button>
        <button type="button" className="button-quiet" onClick={onClose}>Cancel</button>
      </div>
    </form>
  )
}
