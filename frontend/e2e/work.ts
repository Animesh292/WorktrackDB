import type { APIRequestContext } from '@playwright/test'
import { BACKEND } from './addresses'
import { TEMPORARY_PASSWORD } from './fixtures'

/** Prepares data through the real API, as the given person. */
export async function apiAs(request: APIRequestContext, email: string) {
  const call = async (method: string, path: string, token: string, body?: unknown) => {
    const response = await request.fetch(BACKEND + path, { method, data: body, headers: token ? { Authorization: `Bearer ${token}` } : {} })
    if (!response.ok()) throw new Error(`${method} ${path}: ${response.status()} ${await response.text()}`)
    const text = await response.text()
    return text.startsWith('{') ? JSON.parse(text) : null
  }
  const { token } = await call('POST', '/login', '', { work_email: email, password: TEMPORARY_PASSWORD })
  return (method: string, path: string, body?: unknown) => call(method, path, token, body)
}

/** The only project of Design, with Leo as contributor and work in every status of the line. */
export async function projectWithWork(request: APIRequestContext) {
  const admin = await apiAs(request, 'mira@worktrack.test')
  const { projectId } = await admin('POST', '/projects', { projectKey: 'APP', name: 'Customer app', workspaceId: 1, deptId: 'D3' })
  await admin('PATCH', `/projects/${projectId}/status`, { newStatus: 'ACTIVE' })
  await admin('POST', `/projects/${projectId}/members`, { empId: 'EM000006', role: 'CONTRIBUTOR' })
  const work: [string, string[], string?][] = [
    ['Write the release notes', []], ['Plan the next survey', []], ['Translate the settings page', ['READY']],
    ['Remember the last used filter', ['IN_PROGRESS'], '2030-03-04'], ['Speed up the first page', ['IN_PROGRESS'], '2026-12-28'],
    ['Connect the payment provider', ['IN_PROGRESS', 'BLOCKED']], ['New empty state for search', ['IN_PROGRESS', 'IN_REVIEW']],
    ['Sign in with a work email', ['IN_PROGRESS', 'COMPLETED']], ['Import the old contacts', ['IN_PROGRESS', 'COMPLETED']],
  ]
  for (const [title, steps, dueDate] of work) {
    const item = await admin('POST', `/projects/${projectId}/work-items`, { title, type: 'WORK_ITEM', priority: 'MEDIUM', assigneeEmpId: 'EM000006', dueDate })
    for (const newStatus of steps) await admin('PATCH', `/projects/${projectId}/work-items/${item.id}/status`, { newStatus })
  }
}

export async function project(request: APIRequestContext, projectKey: string, name: string, ravi = 'CONTRIBUTOR') {
  const admin = await apiAs(request, 'kiran@worktrack.test')
  const { projectId } = await admin('POST', '/projects', { projectKey, name, workspaceId: 1, deptId: 'D1' })
  await admin('PATCH', `/projects/${projectId}/status`, { newStatus: 'ACTIVE' })
  await admin('POST', `/projects/${projectId}/members`, { empId: 'EM000004', role: ravi })
  return { admin, projectId: projectId as number, path: `/projects/${projectId}` }
}
