import { Fragment, useEffect, useRef, useState, type FormEvent, type ReactNode } from 'react'
import { DndContext, DragOverlay, MouseSensor, TouchSensor, useDraggable, useSensor, useSensors } from '@dnd-kit/core'
import { useQueryClient } from '@tanstack/react-query'
import { Link } from 'react-router'
import { api } from '../../../api/client'
import { useMe } from '../../../auth/useMe'
import { Avatar, PersonSelect } from '../../../components/Person'
import { Dialog, ErrorNote, SelectField } from '../../../components/ui'
import { PRIORITY_LABEL, TYPE_LABEL, useAssignees, type Item, type ItemType, type Priority } from '../../../work/item'
import { useNames } from '../../../work/names'
import { useProject } from '../../../work/project'
import { canEdit } from '../../../work/steps'
import { assignTo } from '../AssignPeople'
import { CardEditor, type EditStart } from './CardEditor'
import { dropIndex, neighbourFor, orderAfter, type Neighbour } from './order'
import { TypeIcon, WorkCard } from './WorkCard'

export type Draft = { title: string; type: ItemType; priority: Priority; dueDate?: string; assigneeEmpId?: string }
export type Lane = {
  id: string
  title: string
  head: ReactNode
  tone?: string
  items: Item[]
  total: number
  empty: string
  loading?: boolean
  /** False where the order is given, such as the last finished first */
  arranged?: boolean
  create?: (draft: Draft) => Promise<unknown>
  more?: () => void
}
type Props = {
  lanes: Lane[]
  layout: 'columns' | 'plan'
  mayEnter: (item: Item, from: string, to: string) => boolean
  move: (item: Item, from: string, to: string) => Promise<unknown>
}
type Target = { lane: string; index: number; card?: number }
type Dragged = { item: Item; lane: string } | { blank: ItemType } | { person: string }

const BLANKS: { type: ItemType; text: string }[] = [
  { type: 'WORK_ITEM', text: 'Something to build or do' },
  { type: 'DEFECT', text: 'Something that is broken' },
  { type: 'ENHANCEMENT', text: 'Something to make better' },
  { type: 'DISCOVERY', text: 'Something to find out' },
]

/** Lanes of cards that can be dragged, by mouse or finger. "Move" on each card does the same without dragging. */
export function Lanes({ lanes, layout, mayEnter, move }: Props) {
  const { projectId, can } = useProject()
  const names = useNames(projectId)
  const queries = useQueryClient()
  const me = useMe().data
  const arrange = can('MANAGE_BACKLOG')
  const assign = can('ASSIGN_WORK_ITEMS')
  const people = useAssignees(projectId, assign)
  const root = useRef<HTMLDivElement>(null)
  const [dragged, setDragged] = useState<Dragged | null>(null)
  const [target, setTarget] = useState<Target | null>(null)
  const aim = useRef<Target | null>(null)
  const [composing, setComposing] = useState<{ lane: string; type: ItemType } | null>(null)
  const [editing, setEditing] = useState<{ id: number; start: EditStart } | null>(null)
  const [moving, setMoving] = useState<{ item: Item; lane: string } | null>(null)
  // The new place is shown at once. It is kept until the server has answered and the lanes are loaded again
  const [pending, setPending] = useState<Record<string, Item[]> | null>(null)
  const [error, setError] = useState<unknown>(null)
  const [said, setSaid] = useState('')
  const sensors = useSensors(
    useSensor(MouseSensor, { activationConstraint: { distance: 6 } }),
    useSensor(TouchSensor, { activationConstraint: { delay: 220, tolerance: 8 } }),
  )
  const itemsOf = (lane: Lane) => pending?.[lane.id] ?? lane.items
  const laneOf = (id: string) => lanes.find((lane) => lane.id === id)
  const enters = (item: Item, from: string, to: string) => (from === to ? arrange && laneOf(to)?.arranged !== false : mayEnter(item, from, to))
  const movable = (item: Item, from: string) => lanes.some((lane) => enters(item, from, lane.id))
  const opens = (lane: Lane) => (!dragged || 'person' in dragged ? true : 'blank' in dragged ? Boolean(lane.create) : enters(dragged.item, dragged.lane, lane.id))

  // The place under the pointer. Measured from the page itself, so that it is also right while a lane scrolls
  useEffect(() => {
    if (!dragged) return
    function follow(event: MouseEvent | TouchEvent) {
      const at = 'touches' in event ? event.touches[0] : event
      if (!at) return
      const element = [...(root.current?.querySelectorAll<HTMLElement>('[data-lane]') ?? [])].find((e) => {
        const box = e.getBoundingClientRect()
        return at.clientX >= box.left && at.clientX <= box.right && at.clientY >= box.top && at.clientY <= box.bottom
      })
      const lane = element && laneOf(element.dataset.lane!)
      let next: Target | null = null
      if (lane && dragged && 'person' in dragged) {
        const card = [...element.querySelectorAll<HTMLElement>('[data-card]')].find((e) => { const box = e.getBoundingClientRect(); return at.clientY >= box.top && at.clientY <= box.bottom })
        if (card) next = { lane: lane.id, index: -1, card: Number(card.dataset.card) }
      } else if (lane && opens(lane)) {
        const middles = [...element.querySelectorAll<HTMLElement>('[data-card]:not([data-dragged])')].map((e) => { const box = e.getBoundingClientRect(); return box.top + box.height / 2 })
        next = { lane: lane.id, index: dropIndex(middles, at.clientY) }
      }
      if (aim.current?.lane === next?.lane && aim.current?.index === next?.index && aim.current?.card === next?.card) return
      aim.current = next
      setTarget(next)
    }
    window.addEventListener('mousemove', follow)
    window.addEventListener('touchmove', follow)
    return () => { window.removeEventListener('mousemove', follow); window.removeEventListener('touchmove', follow) }
  })

  function finish() {
    setDragged(null)
    setTarget(null)
    aim.current = null
  }

  async function place(item: Item, from: string, to: string, index: number) {
    const [source, goal] = [laneOf(from), laneOf(to)]
    if (!source || !goal || pending) return
    const before = itemsOf(goal).map((i) => i.id!)
    const sorted = arrange && goal.arranged !== false
    const neighbour: Neighbour | null = sorted ? neighbourFor(before, item.id!, index) : null
    if (from === to && !neighbour) return
    const rest = itemsOf(goal).filter((i) => i.id !== item.id)
    const now = [...rest.slice(0, index), item, ...rest.slice(index)]
    if (from === to && orderAfter(before, item.id!, index).join() === before.join()) return
    let done = ''
    setError(null)
    setPending({ [from]: itemsOf(source).filter((i) => i.id !== item.id), [to]: now })
    try {
      if (from !== to) await move(item, from, to)
      if (neighbour) await api.PUT('/projects/{projectId}/work-items/{itemId}/place', { params: { path: { projectId, itemId: item.id! } }, body: neighbour, parseAs: 'text' })
      done = `${item.itemKey} is now in ${goal.title}, place ${index + 1}`
    } catch (e) {
      setError(e)
    }
    await refresh()
    setPending(null)
    setSaid(done)
  }

  async function give(item: Item, empId: string) {
    if (pending || item.assigneeEmpId === empId) return
    let done = ''
    setError(null)
    setPending({}) // nothing moves, but nothing else may start meanwhile
    try {
      await assignTo(projectId, item.id!, empId)
      done = `${item.itemKey} is now assigned to ${names.of(empId)}`
    } catch (e) {
      setError(e)
    }
    await refresh()
    setPending(null)
    setSaid(done)
  }

  async function refresh() {
    for (const key of ['project', 'projects', 'dashboard', 'audit']) void queries.invalidateQueries({ queryKey: [key] })
    await queries.invalidateQueries({ queryKey: ['work'] })
  }

  function drop() {
    const at = aim.current
    if (at && dragged) {
      if ('blank' in dragged) setComposing({ lane: at.lane, type: dragged.blank })
      else if ('person' in dragged) {
        const item = lanes.flatMap(itemsOf).find((i) => i.id === at.card)
        if (item) void give(item, dragged.person)
      } else void place(dragged.item, dragged.lane, at.lane, at.index)
    }
    finish()
  }

  const first = lanes.find((lane) => lane.create)
  return (
    <DndContext sensors={sensors} onDragStart={({ active }) => { setDragged(active.data.current as typeof dragged); if ('blank' in active.data.current!) setComposing(null) }} onDragEnd={drop} onDragCancel={finish}
      accessibility={{ announcements: SILENT, screenReaderInstructions: { draggable: '' } }}>
      <div ref={root}>
        {(first || assign) && <div className="card-tools">
        {first && (
          <div className="tray" role="group" aria-label="New cards">
            <p><strong>New cards</strong>Drag in, or press</p>
            {BLANKS.map((blank) => <Blank key={blank.type} {...blank} onPick={() => setComposing({ lane: first.id, type: blank.type })} />)}
          </div>
        )}
        {assign && (
          <div className="crew" role="group" aria-label="People">
            <p><strong>People</strong>Drag onto a card</p>
            <div className="team">
              {people.slice(0, CREW).map((p) => <Member key={p.empId} empId={p.empId} name={names.of(p.empId)} />)}
              {people.length > CREW && <Link to={`/projects/${projectId}/members`}>{people.length - CREW} more</Link>}
              {can('MANAGE_MEMBERS') && <Link to={`/projects/${projectId}/members?open=add`}>Add people</Link>}
            </div>
          </div>
        )}
        </div>}
        <ErrorNote error={error} />
        <p className="sr-only" role="status">{said}</p>
        <div aria-busy={Boolean(pending)} className={`lanes lanes-${layout}${dragged ? ' dragging' : ''}`}>
          {lanes.map((lane) => {
            const items = itemsOf(lane)
            const aimed = target?.lane === lane.id && !target.card
            const line = aimed && dragged && 'item' in dragged && arrange && lane.arranged !== false ? target.index : -1
            let position = 0
            return (
              <section key={lane.id} data-lane={lane.id} aria-label={lane.title} className={`lane tone-${lane.tone ?? 'backlog'}${dragged && !opens(lane) ? ' lane-shut' : ''}${aimed ? ' lane-aimed' : ''}`}>
                <header>{lane.head}</header>
                <ul aria-label={`Cards in ${lane.title}`}>
                  {items.map((item) => {
                    const own = dragged && 'item' in dragged && dragged.item.id === item.id
                    const here = own ? -1 : position++
                    const edited = editing?.id === item.id
                    return (
                      <Fragment key={item.id}>
                        {here === line && <li className="drop-line" aria-hidden="true" />}
                        <CardSlot item={item} lane={lane.id} dragged={Boolean(own)} aimed={target?.card === item.id} enabled={!pending && !edited && movable(item, lane.id)}>
                          {edited ? <CardEditor item={item} start={editing!.start} refresh={refresh} onClose={() => setEditing(null)} /> : <WorkCard item={item} names={names} withStatus={layout === 'plan'} onAssign={assign ? () => setEditing({ id: item.id!, start: 'assignee' }) : undefined}>
                            {canEdit(item, can, me?.empId) && <button type="button" className="card-move" aria-label={`Edit ${item.itemKey}`} title="Edit" onClick={() => setEditing({ id: item.id!, start: 'title' })}><Pencil /></button>}
                            {movable(item, lane.id) && <button type="button" className="card-move" aria-label={`Move ${item.itemKey}`} title="Move" disabled={Boolean(pending)} onClick={() => setMoving({ item, lane: lane.id })}><Dots /></button>}
                          </WorkCard>}
                        </CardSlot>
                      </Fragment>
                    )
                  })}
                  {line >= position && <li className="drop-line" aria-hidden="true" />}
                </ul>
                {lane.loading && <p className="hint">Loading…</p>}
                {!lane.loading && items.length === 0 && composing?.lane !== lane.id && <p className="lane-empty">{lane.empty}</p>}
                {lane.more && <button type="button" className="button-text lane-more" onClick={lane.more}>Show more ({lane.total - lane.items.length} left)</button>}
                {lane.create && (composing?.lane === lane.id
                  ? <Composer key={composing.type} lane={lane.title} type={composing.type} create={async (draft) => { try { await lane.create!(draft) } finally { await refresh() } }} onClose={() => setComposing(null)} />
                  : <button type="button" className="lane-add" onClick={() => setComposing({ lane: lane.id, type: 'WORK_ITEM' })}><span aria-hidden="true">+</span> Add a card<span className="sr-only"> to {lane.title}</span></button>)}
              </section>
            )
          })}
        </div>
      </div>
      <DragOverlay dropAnimation={null}>
        {dragged && ('blank' in dragged
          ? <div className="blank blank-flying"><TypeIcon type={dragged.blank} /><strong>{TYPE_LABEL[dragged.blank]}</strong></div>
          : 'person' in dragged
            ? <div className="person person-flying"><Avatar name={names.of(dragged.person)} />{names.of(dragged.person)}</div>
          : <div className="flying"><WorkCard item={dragged.item} names={names} withStatus={layout === 'plan'} /></div>)}
      </DragOverlay>
      {moving && (
        <MoveDialog {...moving} lanes={lanes.filter((lane) => enters(moving.item, moving.lane, lane.id))} sorted={(lane) => arrange && lane.arranged !== false} onClose={() => setMoving(null)}
          onMove={(to, index) => { setMoving(null); void place(moving.item, moving.lane, to, index) }} />
      )}
    </DndContext>
  )
}

/** What happened is said in the page's own status line, in words a person uses. */
const SILENT = { onDragStart: () => undefined, onDragOver: () => undefined, onDragEnd: () => undefined, onDragCancel: () => undefined }

function Dots() {
  return <svg viewBox="0 0 16 16" aria-hidden="true"><path d="M8 1.500v13M1.500 8h13M5.800 3.700 8 1.500l2.200 2.200M5.800 12.300 8 14.500l2.200-2.200M3.700 5.800 1.500 8l2.200 2.200M12.300 5.800 14.500 8l-2.200 2.200" fill="none" stroke="currentColor" strokeWidth="1.4" strokeLinecap="round" strokeLinejoin="round" /></svg>
}

function Pencil() {
  return <svg viewBox="0 0 16 16" aria-hidden="true"><path d="m10.500 2.800 2.700 2.700L5.700 13l-3.400.7.700-3.400ZM8.800 4.500l2.700 2.700" fill="none" stroke="currentColor" strokeWidth="1.4" strokeLinecap="round" strokeLinejoin="round" /></svg>
}

/** How many people the strip shows before it points to the page with all of them */
const CREW = 12

/** Only for dragging. On every card the name itself opens the same choice for keyboard and screen readers. */
function Member({ empId, name }: { empId: string; name: string }) {
  const { setNodeRef, listeners } = useDraggable({ id: `person:${empId}`, data: { person: empId } })
  return <span ref={setNodeRef} className="person person-movable" title={`Drag ${name} onto a card`} {...listeners}><Avatar name={name} />{name}</span>
}

function CardSlot({ item, lane, dragged, aimed, enabled, children }: { item: Item; lane: string; dragged: boolean; aimed: boolean; enabled: boolean; children: ReactNode }) {
  // The lane is part of the id: after a move a card can be in both lanes for a moment, and with one id the library would forget the card that stays
  const { setNodeRef, listeners } = useDraggable({ id: `item:${lane}:${item.id}`, data: { item, lane }, disabled: !enabled })
  return <li ref={setNodeRef} data-card={item.id} data-dragged={dragged || undefined} className={[enabled && 'movable', aimed && 'card-aimed'].filter(Boolean).join(' ') || undefined} {...listeners}>{children}</li>
}

function Blank({ type, text, onPick }: { type: ItemType; text: string; onPick: () => void }) {
  const { setNodeRef, listeners } = useDraggable({ id: `new:${type}`, data: { blank: type } })
  return <button ref={setNodeRef} type="button" className="blank" title={text} {...listeners} onClick={onPick}><TypeIcon type={type} /><strong>{TYPE_LABEL[type]}</strong></button>
}

/** Stays open after a card was added, so that several can be written one after the other. */
function Composer({ lane, type: preset, create, onClose }: { lane: string; type: ItemType; create: (draft: Draft) => Promise<unknown>; onClose: () => void }) {
  const [draft, setDraft] = useState<Draft>({ title: '', type: preset, priority: 'MEDIUM', dueDate: '', assigneeEmpId: '' })
  const { projectId, can } = useProject()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<unknown>(null)
  const title = useRef<HTMLInputElement>(null)
  useEffect(() => { title.current?.focus(); title.current?.scrollIntoView({ block: 'nearest' }) }, [])
  async function submit(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    setError(null)
    try {
      await create({ ...draft, title: draft.title.trim(), dueDate: draft.dueDate || undefined, assigneeEmpId: draft.assigneeEmpId || undefined })
      setDraft((old) => ({ ...old, title: '' }))
      title.current?.focus()
    } catch (e) {
      setError(e)
    }
    setBusy(false)
  }
  return (
    <form className="composer" aria-label={`New card in ${lane}`} onSubmit={submit} onKeyDown={(e) => { if (e.key === 'Escape') onClose() }}>
      <ErrorNote error={error} />
      <input ref={title} aria-label="Title of the new card" placeholder="What needs to be done?" required pattern=".*\S.*" maxLength={255} value={draft.title} onChange={(e) => setDraft({ ...draft, title: e.target.value })} />
      <div className="composer-fields">
        <label>Type<select aria-label="Type of the new card" value={draft.type} onChange={(e) => setDraft({ ...draft, type: e.target.value as ItemType })}>
          {Object.entries(TYPE_LABEL).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
        </select></label>
        <label>Priority<select aria-label="Priority of the new card" value={draft.priority} onChange={(e) => setDraft({ ...draft, priority: e.target.value as Priority })}>
          {Object.entries(PRIORITY_LABEL).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
        </select></label>
        {can('ASSIGN_WORK_ITEMS') && <label className="field-wide">Assignee<PersonSelect aria-label="Assignee of the new card" projectId={projectId} value={draft.assigneeEmpId} onChange={(e) => setDraft({ ...draft, assigneeEmpId: e.target.value })} /></label>}
        <label>Due<input aria-label="Due date of the new card" type="date" value={draft.dueDate} onChange={(e) => setDraft({ ...draft, dueDate: e.target.value })} /></label>
      </div>
      <div className="actions">
        <button type="submit" disabled={busy}>{busy ? 'Adding…' : 'Add card'}</button>
        <button type="button" className="button-quiet" onClick={onClose}>Close</button>
      </div>
    </form>
  )
}

function MoveDialog({ item, lane, lanes, sorted, onMove, onClose }: { item: Item; lane: string; lanes: Lane[]; sorted: (lane: Lane) => boolean; onMove: (to: string, index: number) => void; onClose: () => void }) {
  const [to, setTo] = useState(lanes.some((l) => l.id === lane) ? lane : lanes[0]?.id ?? '')
  const [index, setIndex] = useState(0)
  const goal = lanes.find((l) => l.id === to)
  const others = goal?.items.filter((i) => i.id !== item.id) ?? []
  const submit = (event: FormEvent) => { event.preventDefault(); onMove(to, index) }
  return (
    <Dialog title={`Move ${item.itemKey}`} onClose={onClose}>
      <form onSubmit={submit}>
        <p>{item.title}</p>
        <SelectField label="To" value={to} onChange={(e) => { setTo(e.target.value); setIndex(0) }}>
          {lanes.map((l) => <option key={l.id} value={l.id}>{l.title}{l.id === lane && ' (now)'}</option>)}
        </SelectField>
        {goal && sorted(goal) && (
          <SelectField label="Place" value={index} onChange={(e) => setIndex(Number(e.target.value))}>
            <option value={0}>First</option>
            {others.map((other, i) => <option key={other.id} value={i + 1}>After {other.itemKey} {other.title}</option>)}
          </SelectField>
        )}
        <div className="actions">
          <button type="submit">Move</button>
          <button type="button" className="button-quiet" onClick={onClose}>Cancel</button>
        </div>
      </form>
    </Dialog>
  )
}
