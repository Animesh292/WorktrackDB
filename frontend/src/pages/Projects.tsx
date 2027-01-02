import { useEffect, useState } from 'react'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useSearchParams } from 'react-router'
import { api, data } from '../api/client'
import { useMe } from '../auth/useMe'
import { ProjectRows } from '../components/ProjectRows'
import { Dialog, ErrorNote, Field, Intro, Loading, Pager, SelectField, usePage } from '../components/ui'
import { HEALTH, HEALTHS, NEEDS_ATTENTION, type Health } from '../work/health'
import { PROJECT_STATUS, type ProjectStatus } from '../work/project'
import { useDepartments } from './people/useDepartments'
import { NewProject } from './project/NewProject'

const ORDERS = { ATTENTION: 'Needs attention first', DEADLINE: 'Next target date', NAME: 'Name' } as const
type Order = keyof typeof ORDERS

/** Every project the person can open. All filters are in the address, so the dashboard can link to any of them. */
export function Projects() {
  const me = useMe().data
  const { places } = useDepartments()
  const [params, setParams] = useSearchParams()
  const [creating, setCreating] = useState(false)
  const [text, setText] = useState(params.get('q') ?? '')
  const page = usePage()
  const leads = me?.role !== 'Staff'

  const requested = params.get('status') ?? ''
  const status = requested in PROJECT_STATUS ? (requested as ProjectStatus) : undefined
  const health = params.getAll('health').filter((h): h is Health => h in HEALTH)
  const order = ((params.get('order') ?? '') in ORDERS ? params.get('order') : 'ATTENTION') as Order
  const [workspace, deptId] = (params.get('department') ?? '').split(':')
  const due = Number(params.get('due')) || undefined
  const query = {
    q: params.get('q') || undefined, status, health: health.length ? health : undefined, order, mine: params.get('mine') === 'true' || undefined,
    inUse: params.get('inUse') === 'true' || Boolean(due) || undefined, dueWithinDays: due && due > 0 && due <= 3650 ? Math.floor(due) : undefined,
    workspaceId: Number(workspace) || undefined, deptId: deptId || undefined, page, size: 20,
  }
  const projects = useQuery({ queryKey: ['projects', query], queryFn: () => data(api.GET('/portfolio/projects', { params: { query } })), placeholderData: keepPreviousData })
  const choose = (changes: Record<string, string | string[]>) => setParams((old) => {
    const next = new URLSearchParams(old)
    for (const [name, value] of Object.entries(changes)) {
      next.delete(name)
      for (const v of [value].flat()) if (v) next.append(name, v)
    }
    next.delete('page')
    return next
  })
  useEffect(() => {
    if (text.trim() === (params.get('q') ?? '')) return
    const timer = setTimeout(() => choose({ q: text.trim() }), 300)
    return () => clearTimeout(timer)
  })
  // One list for status and health, because a project that is not running has no health
  const state = health.length === NEEDS_ATTENTION.length ? 'attention' : health[0] ?? (due ? 'due' : status ?? (query.inUse ? 'inUse' : ''))
  const filtered = [...params.keys()].some((name) => name !== 'page' && name !== 'order')
  const total = projects.data?.totalElements ?? 0

  return (
    <div className="wide page">
      <title>Projects, WorkTrack</title>
      <div className="title-row">
        <h1>Projects</h1>
        {leads && <button type="button" onClick={() => setCreating(true)}>New project</button>}
      </div>
      <Intro>A project brings together the people, the work and the dates of one goal. Projects that need attention come first.</Intro>
      <form className="filters" onSubmit={(e) => e.preventDefault()}>
        <Field label="Search" type="search" placeholder="Name or key" value={text} onChange={(e) => setText(e.target.value)} />
        <SelectField label="State" value={state} onChange={(e) => {
          const value = e.target.value
          choose({ status: value in PROJECT_STATUS ? value : '', health: value === 'attention' ? NEEDS_ATTENTION : value in HEALTH ? value : '', inUse: value === 'inUse' ? 'true' : '', due: value === 'due' ? '30' : '' })
        }}>
          <option value="">All</option>
          <option value="inUse">All in use</option>
          <option value="attention">Need attention</option>
          <option value="due">Due soon</option>
          <optgroup label="Health">{HEALTHS.map((h) => <option key={h} value={h}>{HEALTH[h].label}</option>)}</optgroup>
          <optgroup label="Status">{Object.entries(PROJECT_STATUS).map(([value, { label }]) => <option key={value} value={value}>{label}</option>)}</optgroup>
        </SelectField>
        {leads && places.length > 1 && (
          <SelectField label="Department" value={params.get('department') ?? ''} onChange={(e) => choose({ department: e.target.value })}>
            <option value="">All</option>
            {places.map((p) => <option key={`${p.workspaceId}:${p.deptId}`} value={`${p.workspaceId}:${p.deptId}`}>{p.deptName}, {p.workspaceName}</option>)}
          </SelectField>
        )}
        {leads && (
          <SelectField label="Membership" value={query.mine ? 'true' : ''} onChange={(e) => choose({ mine: e.target.value })}>
            <option value="">All projects</option>
            <option value="true">I am a member</option>
          </SelectField>
        )}
        <SelectField label="Order" value={order} onChange={(e) => choose({ order: e.target.value === 'ATTENTION' ? '' : e.target.value })}>
          {Object.entries(ORDERS).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
        </SelectField>
      </form>
      <ErrorNote error={projects.error} onRetry={() => void projects.refetch()} />
      {projects.isPending && <Loading />}
      {projects.data && total > 0 && <p className="hint" role="status">{total === 1 ? '1 project' : `${total} projects`}</p>}
      {projects.data && projects.data.content?.length === 0 && (
        <p className="empty-state">{filtered
          ? <><strong>No project matches</strong>Change or clear a filter.</>
          : <><strong>No project yet</strong>{leads ? 'Create the first one.' : 'You are not a member of a project yet. A project owner or your administrator can add you.'}</>}</p>
      )}
      <ProjectRows projects={projects.data?.content ?? []} label="Projects" withRole />
      {projects.data && <Pager data={projects.data} />}
      {creating && <Dialog wide title="New project" onClose={() => setCreating(false)}><NewProject onClose={() => setCreating(false)} /></Dialog>}
    </div>
  )
}

export function Status({ status }: { status?: ProjectStatus }) {
  if (!status) return null
  return <span className={`status tone-${PROJECT_STATUS[status].tone}`}>{PROJECT_STATUS[status].label}</span>
}
