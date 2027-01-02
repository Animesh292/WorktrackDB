import { useState, type FormEvent } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { api, data } from '../../api/client'
import { Avatar, PersonSelect } from '../../components/Person'
import { Dialog, ErrorNote, Loading } from '../../components/ui'
import { PRIORITY_LABEL, useAssignees, type Item } from '../../work/item'
import { useNames } from '../../work/names'
import { useChange, useProject } from '../../work/project'
import { loadOf, shareOut } from '../../work/share'
import type { Sprint } from '../../work/sprint'

export const assignTo = (projectId: number, itemId: number, empId: string) =>
  data(api.PATCH('/projects/{projectId}/work-items/{itemId}/assignee', { params: { path: { projectId, itemId } }, body: { assigneeEmpId: empId || undefined } }))

/** The open cards of a sprint. */
export function useSprintCards(projectId: number, sprintId: number) {
  const query = { sprintId, open: true, size: 100, sort: 'boardPosition,itemNumber,asc' }
  return useQuery({ queryKey: ['work', projectId, 'team', sprintId], queryFn: () => data(api.GET('/projects/{projectId}/work-items', { params: { path: { projectId }, query } })) })
}

/** All open cards of one sprint with their people, one by one or shared out at once. */
export function AssignPeople({ sprint, onClose }: { sprint: Sprint; onClose: () => void }) {
  const { projectId, can } = useProject()
  const names = useNames(projectId)
  const people = useAssignees(projectId)
  const cards = useSprintCards(projectId, sprint.id!)
  const [chosen, setChosen] = useState<Record<number, string>>({})
  const [out, setOut] = useState<string[]>([])
  const items = cards.data?.content ?? []
  const who = (item: Item) => chosen[item.id!] ?? item.assigneeEmpId ?? ''
  const changed = items.filter((item) => who(item) !== (item.assigneeEmpId ?? ''))
  const save = useChange(async () => { for (const item of changed) await assignTo(projectId, item.id!, who(item)) }, onClose)
  const load = new Map(loadOf(items, chosen).map((l) => [l.empId, l]))
  const sharing = people.filter((p) => !out.includes(p.empId)).map((p) => p.empId)
  const submit = (event: FormEvent) => { event.preventDefault(); save.mutate(undefined) }

  return (
    <Dialog wide title={`Assign people to ${sprint.name}`} onClose={onClose}>
      <form onSubmit={submit}>
        <ErrorNote error={save.error ?? cards.error} />
        <fieldset className="share">
          <legend>Who takes part?</legend>
          <div className="team">
            {people.map(({ empId }) => (
              <label key={empId} className="person">
                <input type="checkbox" checked={!out.includes(empId)} onChange={(e) => setOut((old) => (e.target.checked ? old.filter((id) => id !== empId) : [...old, empId]))} />
                <Avatar name={names.of(empId)} />{names.of(empId)}<b>{load.get(empId)?.cards ?? 0}<span className="sr-only"> cards</span></b>
              </label>
            ))}
            {can('MANAGE_MEMBERS') && <Link to={`/projects/${projectId}/members?open=add`}>Add people</Link>}
          </div>
          <button type="button" className="button-quiet" disabled={!load.get('') || sharing.length === 0} onClick={() => setChosen((old) => shareOut(items, old, sharing))}>Share out unassigned cards</button>
        </fieldset>
        {cards.isPending && <Loading />}
        {cards.data && items.length === 0 && <p>No open cards in this sprint. Drag some into it first.</p>}
        <ul className="assign-list" aria-label="Cards to assign">
          {items.map((item) => (
            <li key={item.id}>
              <div><strong>{item.title}</strong><span>{[item.itemKey, item.priority && PRIORITY_LABEL[item.priority], item.estimationPoints != null && `${item.estimationPoints} ${item.estimationPoints === 1 ? 'pt' : 'pts'}`].filter(Boolean).join(', ')}</span></div>
              <PersonSelect projectId={projectId} aria-label={`Assignee of ${item.itemKey}`} current={item.assigneeEmpId} value={who(item)} onChange={(e) => setChosen((old) => ({ ...old, [item.id!]: e.target.value }))} />
            </li>
          ))}
        </ul>
        {(cards.data?.totalElements ?? 0) > items.length && <p className="hint">These are the first {items.length} cards. Save, then assign the others on the plan.</p>}
        <div className="actions">
          <button type="submit" disabled={save.isPending || changed.length === 0}>{save.isPending ? 'Saving…' : changed.length === 0 ? 'Save' : `Save ${changed.length} ${changed.length === 1 ? 'change' : 'changes'}`}</button>
          <button type="button" className="button-quiet" onClick={onClose}>Cancel</button>
        </div>
      </form>
    </Dialog>
  )
}
