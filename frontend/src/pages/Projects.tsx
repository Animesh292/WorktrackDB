import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Link, useSearchParams } from 'react-router'
import { api, data } from '../api/client'
import { useMe, type Me } from '../auth/useMe'
import { Dialog, ErrorNote, Loading, Pager, SelectField, usePage } from '../components/ui'
import { longDate } from '../work/dates'
import { PROJECT_STATUS, ROLE_LABEL, type Project, type ProjectRole, type ProjectStatus } from '../work/project'
import { ProjectForm } from './project/ProjectForm'

type Row = { project: Project; role?: string }
type RowPage = { rows: Row[]; number?: number; totalPages?: number; totalElements?: number }

/** "mine", "department:1:D1" or "workspace:1". What can be chosen depends on the role, and the backend checks it. */
async function load(view: string, status: ProjectStatus | undefined, page: number): Promise<RowPage> {
  const query = { page, size: 20, sort: 'name,asc' }
  const [kind, workspace, deptId] = view.split(':')
  if (kind === 'department' && deptId) {
    const result = await data(api.GET('/workspaces/{workspaceId}/departments/{deptId}/projects', { params: { path: { workspaceId: Number(workspace), deptId }, query } }))
    return { ...result, rows: result.content?.map((project) => ({ project })) ?? [] }
  }
  if (kind === 'workspace') {
    const result = await data(api.GET('/workspaces/{workspaceId}/projects', { params: { path: { workspaceId: Number(workspace) }, query } }))
    return { ...result, rows: result.content?.map((project) => ({ project })) ?? [] }
  }
  const result = await data(api.GET('/projects/mine', { params: { query: { ...query, sort: undefined, status } } }))
  return { ...result, rows: result.content?.map((row) => ({ project: row.project ?? {}, role: row.myRole })) ?? [] }
}

function useViews(me: Me | undefined): [string, string][] {
  const workspaces = useQuery({ queryKey: ['active-workspaces'], queryFn: () => data(api.GET('/workspaces/active')), enabled: me?.role === 'Super-Admin' })
  const mine: [string, string] = ['mine', 'Projects I am a member of']
  if (me?.role === 'Admin') return [...(me.departments ?? []).map((d): [string, string] => [`department:${d.workspaceId}:${d.deptId}`, `All of ${d.deptName}, ${d.workspaceName}`]), mine]
  if (me?.role === 'Super-Admin') return [mine, ...(workspaces.data ?? []).map((w): [string, string] => [`workspace:${w.workspaceId}`, `All of ${w.workspaceName}`])]
  return [mine]
}

export function Projects() {
  const me = useMe().data
  const views = useViews(me)
  const [params, setParams] = useSearchParams()
  const [creating, setCreating] = useState(false)
  const page = usePage()
  const view = params.get('view') ?? views[0]?.[0] ?? 'mine'
  const requested = params.get('status') ?? ''
  const status = requested in PROJECT_STATUS ? (requested as ProjectStatus) : undefined
  const projects = useQuery({ queryKey: ['projects', view, status, page], queryFn: () => load(view, status, page) })
  const choose = (name: string, value: string) => {
    const next = new URLSearchParams(params)
    if (value) next.set(name, value)
    else next.delete(name)
    next.delete('page')
    if (name === 'view') next.delete('status')
    setParams(next)
  }

  return (
    <div className="wide page">
      <title>Projects, WorkTrack</title>
      <div className="title-row">
        <h1>Projects</h1>
        {me?.role !== 'Staff' && <button type="button" onClick={() => setCreating(true)}>New project</button>}
      </div>
      <div className="filters">
        {views.length > 1 && (
          <SelectField label="Show" value={view} onChange={(e) => choose('view', e.target.value)}>
            {views.map(([value, label]) => <option key={value} value={value}>{label}</option>)}
          </SelectField>
        )}
        {view === 'mine' && (
          <SelectField label="Status" value={status ?? ''} onChange={(e) => choose('status', e.target.value)}>
            <option value="">All</option>
            {Object.entries(PROJECT_STATUS).map(([value, { label }]) => <option key={value} value={value}>{label}</option>)}
          </SelectField>
        )}
      </div>
      <ErrorNote error={projects.error} onRetry={() => void projects.refetch()} />
      {projects.isPending && <Loading />}
      {projects.data?.rows.length === 0 && <p>{status ? 'No project has this status.' : view === 'mine' ? 'You are not a member of a project yet. A project owner or your administrator can add you.' : 'There is no project here yet.'}</p>}
      <ul className="project-list">
        {projects.data?.rows.map(({ project, role }) => (
          <li key={project.projectId}>
            <Status status={project.status} />
            <div>
              <Link to={`/projects/${project.projectId}`}>{project.name}</Link>
              <span>{[project.projectKey, project.workspaceName, role && ROLE_LABEL[role as ProjectRole]].filter(Boolean).join(', ')}</span>
            </div>
            <span className="when">{project.status === 'COMPLETED' && project.actualCompletionDate ? `Completed ${longDate(project.actualCompletionDate)}` : project.targetEndDate ? `Target ${longDate(project.targetEndDate)}` : 'No target date'}</span>
          </li>
        ))}
      </ul>
      {projects.data && <Pager data={projects.data} />}
      {creating && <Dialog title="New project" onClose={() => setCreating(false)}><ProjectForm onClose={() => setCreating(false)} /></Dialog>}
    </div>
  )
}

export function Status({ status }: { status?: ProjectStatus }) {
  if (!status) return null
  return <span className={`status tone-${PROJECT_STATUS[status].tone}`}>{PROJECT_STATUS[status].label}</span>
}
