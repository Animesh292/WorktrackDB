import { useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { api, data } from '../../../api/client'
import { useMe } from '../../../auth/useMe'
import { PersonSelect } from '../../../components/Person'
import { ErrorNote } from '../../../components/ui'
import { useHere } from '../../../work/back'
import { changesOf, formOf, PRIORITY_LABEL, type Item } from '../../../work/item'
import { useProject } from '../../../work/project'
import { canEdit } from '../../../work/steps'
import { assignTo } from '../AssignPeople'

export type EditStart = 'title' | 'assignee'

/** The card itself as a form, for what changes most. Everything else is on the page of the item. */
export function CardEditor({ item, start, refresh, onClose }: { item: Item; start: EditStart; refresh: () => Promise<unknown>; onClose: () => void }) {
  const { projectId, can } = useProject()
  const me = useMe().data
  const here = useHere()
  const [before] = useState(() => formOf(item))
  const [form, setForm] = useState(before)
  const [assignee, setAssignee] = useState(item.assigneeEmpId ?? '')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<unknown>(null)
  const details = canEdit(item, can, me?.empId)
  const set = (name: keyof typeof form) => (e: { target: { value: string } }) => setForm((old) => ({ ...old, [name]: e.target.value }))

  async function submit(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    setError(null)
    try {
      const changes = changesOf(before, { ...form, title: form.title.trim() })
      // The details first: somebody who gives the card away may not be allowed to edit it afterwards
      if (Object.keys(changes).length > 0) await data(api.PUT('/projects/{projectId}/work-items/{itemId}', { params: { path: { projectId, itemId: item.id! } }, body: changes }))
      if (assignee !== (item.assigneeEmpId ?? '')) await assignTo(projectId, item.id!, assignee)
      await refresh()
      onClose()
    } catch (e) {
      setError(e)
      setBusy(false)
      void refresh()
    }
  }
  return (
    <form className="composer card-editor" aria-label={`Edit ${item.itemKey}`} onSubmit={submit} onKeyDown={(e) => { if (e.key === 'Escape') { e.preventDefault(); onClose() } }}>
      <ErrorNote error={error} />
      {details && <label>Title<input autoFocus={start === 'title'} required pattern=".*\S.*" maxLength={255} value={form.title} onChange={set('title')} /></label>}
      <div className="composer-fields">
        {can('ASSIGN_WORK_ITEMS') && <label className="field-wide">Assignee<PersonSelect autoFocus={start === 'assignee' || !details} projectId={projectId} current={item.assigneeEmpId} value={assignee} onChange={(e) => setAssignee(e.target.value)} /></label>}
        {details && (
          <>
            <label>Priority<select value={form.priority} onChange={set('priority')}>{Object.entries(PRIORITY_LABEL).map(([value, label]) => <option key={value} value={value}>{label}</option>)}</select></label>
            <label>Due<input type="date" min={form.startDate || undefined} value={form.dueDate} onChange={set('dueDate')} /></label>
            <label>Points<input type="number" min={0} max={2147483647} step={1} value={form.estimationPoints} onChange={set('estimationPoints')} /></label>
          </>
        )}
      </div>
      <div className="actions">
        <button type="submit" disabled={busy}>{busy ? 'Saving…' : 'Save'}</button>
        <button type="button" className="button-quiet" onClick={onClose}>Cancel</button>
        <Link to={`/projects/${projectId}/work-items/${item.id}`} state={here}>All details</Link>
      </div>
    </form>
  )
}
