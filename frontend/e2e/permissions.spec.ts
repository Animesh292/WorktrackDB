import { expect, test, type APIRequestContext, type Page } from '@playwright/test'
import type { Item } from '../src/work/item'
import { canEdit, nextSteps } from '../src/work/steps'
import type { Permission, Permissions } from '../src/work/project'
import type { WorkStatus } from '../src/work/status'
import { open } from './fixtures'
import { apiAs, project } from './work'

/** What the pages offer must be exactly what the backend accepts, for every role in a project. */
const ROLES = ['OWNER', 'MANAGER', 'CONTRIBUTOR', 'VIEWER', 'Super-Admin'] as const
type Call = Awaited<ReturnType<typeof apiAs>>

async function allowed(call: Promise<unknown>): Promise<boolean> {
  try {
    await call
    return true
  } catch (error) {
    // Only a refusal counts. Anything else is a mistake in this test
    if (!/: 403 |PROJECT_CLOSED/.test(String(error))) throw error
    return false
  }
}

async function prepare(request: APIRequestContext, key: string, role: (typeof ROLES)[number]) {
  const { admin, path, projectId } = await project(request, key, `Rights ${key}`, role === 'Super-Admin' ? 'VIEWER' : role)
  await admin('POST', `${path}/members`, { empId: 'EM000003', role: 'CONTRIBUTOR' })
  const email = role === 'Super-Admin' ? 'asha@worktrack.test' : 'ravi@worktrack.test'
  return { admin, path, projectId, email, actor: await apiAs(request, email), empId: role === 'Super-Admin' ? 'EM000001' : 'EM000004' }
}
const can = (granted: Permissions) => (permission: Permission) => !granted.readOnly && (granted.permissions?.includes(permission) ?? false)

const WAY: Record<WorkStatus, WorkStatus[]> = {
  BACKLOG: [], READY: ['READY'], IN_PROGRESS: ['IN_PROGRESS'], IN_REVIEW: ['IN_PROGRESS', 'IN_REVIEW'], BLOCKED: ['IN_PROGRESS', 'BLOCKED'], COMPLETED: ['IN_PROGRESS', 'COMPLETED'], CANCELLED: ['CANCELLED'],
}
const STATUSES = Object.keys(WAY) as WorkStatus[]

for (const [i, role] of ROLES.entries()) {
  test(`${role}: every step of an item that is offered is accepted, and no other`, async ({ request }) => {
    test.setTimeout(120_000)
    const { admin, actor, path, empId } = await prepare(request, `STEP${i}`, role)
    const granted = await actor('GET', `${path}/members/me/permissions`)
    const assignees = role === 'VIEWER' || role === 'Super-Admin' ? ['EM000003'] : ['EM000003', empId]
    for (const assigneeEmpId of assignees) {
      for (const from of STATUSES) {
        const fresh = async () => {
          const item = await admin('POST', `${path}/work-items`, { title: 'Step', type: 'WORK_ITEM', assigneeEmpId })
          for (const newStatus of WAY[from]) await admin('PATCH', `${path}/work-items/${item.id}/status`, { newStatus })
          return (await admin('GET', `${path}/work-items/${item.id}`)) as Item
        }
        let item = await fresh()
        const offered = nextSteps(item, can(granted), empId)
        const accepted: WorkStatus[] = []
        for (const newStatus of STATUSES.filter((s) => s !== from)) {
          const done = await actor('PATCH', `${path}/work-items/${item.id}/status`, { newStatus }).then(() => true, (e) => { if (!/: (400|403|409|422) /.test(String(e))) throw e; return false })
          if (done) { accepted.push(newStatus); item = await fresh() }
        }
        expect([...offered].sort(), `${from}, assigned to ${assigneeEmpId}`).toEqual(accepted.sort())
        expect(canEdit(item, can(granted), empId)).toBe(await allowed(actor('PUT', `${path}/work-items/${item.id}`, { title: 'Edited' })))
      }
    }
  })

  test(`${role}: every button that is shown is accepted, and no other`, async ({ page, request }) => {
    const { admin, actor, path, email } = await prepare(request, `BTN${i}`, role)
    const item = async () => (await admin('POST', `${path}/work-items`, { title: 'Of Noor', type: 'WORK_ITEM', assigneeEmpId: 'EM000003' })).id
    const sprint = async () => (await admin('POST', `${path}/sprints`, { name: 'Next', startDate: '2030-01-01', endDate: '2030-01-14' })).id
    const [itemId, sprintId] = [await item(), await sprint()]
    await admin('POST', `${path}/sprints/${sprintId}/work-items`, { workItemIds: [itemId] })
    const commentId = (await admin('POST', `${path}/work-items/${itemId}/comments`, { content: 'By Kiran' })).id
    const members = (await admin('GET', `${path}/members`)).content as { id: number; empId: string }[]
    const member = (empId: string) => members.find((m) => m.empId === empId)!.id
    const row = (text: string) => (p: Page) => p.getByRole('region', { name: 'Members' }).getByRole('listitem').filter({ hasText: text })
    const main = (p: Page) => p.getByRole('main')

    const shown: Record<string, boolean> = {}
    async function look(address: string, ready: string, buttons: [string, ((p: Page) => ReturnType<Page['locator']>)?][]) {
      await page.goto(path + address)
      await expect(page.getByText(ready).first()).toBeVisible()
      await page.waitForLoadState('networkidle')
      for (const [name, within = main] of buttons) shown[`${name}${within === main ? '' : ` ${within(page)}`.replace(/.*(EM\d+).*/, ' $1')}`] = (await within(page).getByRole('button', { name, exact: true }).count()) > 0
    }
    await open(page, email, path)
    await look('', 'About this project', [['Edit details'], ['Complete project'], ['Retire project']])
    await look('/work-items', 'Of Noor', [['New item']])
    await look(`/work-items/${itemId}`, 'By Kiran', [['Edit'], ['Change assignee'], ['Add a part'], ['Comment'], ['Edit comment'], ['Delete comment']])
    await look('/sprints', 'Next', [['New sprint']])
    await look(`/sprints/${sprintId}`, 'Of Noor', [['Start sprint'], ['Cancel sprint'], ['Add items']])
    await look('/members', 'EM000002', [['Add a member'], ['Change role', row('EM000003')], ['Remove', row('EM000003')], ['Transfer ownership', row('EM000002')], ['Change role', row('EM000002')], ['Remove', row('EM000002')]])

    // The same things through the API. The harmless ones first, closing the project last
    const call: Call = actor
    const other = await item()
    const tries: [string, () => Promise<unknown>][] = [
      ['Edit details', () => call('PUT', path, { name: 'Renamed' })],
      ['New item', () => call('POST', `${path}/work-items`, { title: 'New', type: 'WORK_ITEM' })],
      ['Edit', () => call('PUT', `${path}/work-items/${itemId}`, { title: 'Edited' })],
      ['Change assignee', () => call('PATCH', `${path}/work-items/${itemId}/assignee`, { assigneeEmpId: null })],
      ['Add a part', () => call('POST', `${path}/work-items`, { title: 'Part', type: 'ACTION_STEP', parentId: itemId })],
      ['Comment', () => call('POST', `${path}/work-items/${itemId}/comments`, { content: 'x' })],
      ['Edit comment', () => call('PUT', `${path}/work-items/${itemId}/comments/${commentId}`, { content: 'x' })],
      ['Delete comment', () => call('DELETE', `${path}/work-items/${itemId}/comments/${commentId}`)],
      ['New sprint', () => call('POST', `${path}/sprints`, { name: 'Mine', startDate: '2030-02-01', endDate: '2030-02-14' })],
      ['Add items', () => call('POST', `${path}/sprints/${sprintId}/work-items`, { workItemIds: [other] })],
      ['Start sprint', () => call('POST', `${path}/sprints/${sprintId}/start`)],
      ['Cancel sprint', () => call('POST', `${path}/sprints/${sprintId}/cancel`)],
      ['Change role EM000003', () => call('PUT', `${path}/members/${member('EM000003')}/role`, { role: 'VIEWER' })],
      ['Remove EM000003', () => call('DELETE', `${path}/members/${member('EM000003')}`)],
      ['Add a member', () => call('POST', `${path}/members`, { empId: 'EM000003', role: 'VIEWER' })],
      ['Transfer ownership EM000002', () => call('POST', `${path}/members/transfer-ownership`, { currentOwnerEmpId: 'EM000002', newOwnerEmpId: 'EM000003' })],
    ]
    const accepted: Record<string, boolean> = {}
    for (const [name, run] of tries) {
      if (name === 'Add a member' && accepted['Remove EM000003'] === false) await admin('DELETE', `${path}/members/${member('EM000003')}`)
      accepted[name] = await allowed(run())
    }
    // Whoever may manage owners is stopped only by the rule about the last one
    const lastOwner = (error: unknown) => { if (!/LAST_PROJECT_OWNER/.test(String(error))) throw error }
    await admin('POST', `${path}/members`, { empId: 'EM000003', role: 'OWNER' }).catch(() => undefined)
    const { content } = await admin('GET', `${path}/members`)
    const owner = content.find((m: { role: string; empId: string }) => m.role === 'OWNER' && m.empId !== 'EM000004').id
    accepted['Change role EM000002'] = await allowed(call('PUT', `${path}/members/${owner}/role`, { role: 'VIEWER' }).catch(lastOwner))
    await admin('PUT', `${path}/members/${owner}/role`, { role: 'OWNER' })
    accepted['Remove EM000002'] = await allowed(call('DELETE', `${path}/members/${owner}`).catch(lastOwner))
    accepted['Retire project'] = await allowed(call('PATCH', `${path}/status`, { newStatus: 'RETIRED' }))
    if (accepted['Retire project']) await call('PATCH', `${path}/status`, { newStatus: 'ACTIVE' })
    accepted['Complete project'] = await allowed(call('PATCH', `${path}/status`, { newStatus: 'COMPLETED' }))
    expect(shown).toEqual(accepted)
  })
}
