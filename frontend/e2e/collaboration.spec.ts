import { expect, test, type Page } from '@playwright/test'
import { BACKEND } from './addresses'
import { open } from './fixtures'
import { apiAs, project } from './work'

const KIRAN = 'kiran@worktrack.test'
const RAVI = 'ravi@worktrack.test'
const button = (page: Page, name: string) => page.getByRole('button', { name, exact: true })
const comments = (page: Page) => page.getByRole('list', { name: 'Comments' }).getByRole('listitem')
const history = (page: Page) => page.getByRole('list', { name: 'History' }).getByRole('listitem')
const notes = (page: Page) => page.getByRole('list', { name: 'Notifications' }).getByRole('listitem')

test('comments are written, edited and deleted, and never become markup', async ({ page, request }) => {
  const { admin, path } = await project(request, 'TALK', 'Talk project')
  const item = await admin('POST', `${path}/work-items`, { title: 'Discuss me', type: 'WORK_ITEM' })
  await admin('POST', `${path}/work-items/${item.id}/comments`, { content: 'From Kiran' })
  await open(page, RAVI, `${path}/work-items/${item.id}`)
  await page.getByLabel('Add a comment').fill('Hello @EM000002 <img src=x onerror=alert(1)>\nsecond line')
  await button(page, 'Comment').click()
  await expect(comments(page)).toHaveCount(2)
  await expect(comments(page).nth(1)).toContainText('<img src=x onerror=alert(1)>')
  await expect(comments(page).nth(1)).toContainText('Just now')
  await expect(page.getByLabel('Add a comment')).toHaveValue('')
  await expect(comments(page).nth(0).getByRole('button')).toHaveCount(0)
  await comments(page).nth(1).getByRole('button', { name: 'Edit comment' }).click()
  await page.getByRole('dialog').getByLabel('Comment').fill('Corrected')
  await button(page, 'Save').click()
  await expect(comments(page).nth(1)).toContainText('edited')
  await comments(page).nth(1).getByRole('button', { name: 'Delete comment' }).click()
  await button(page, 'Delete').click()
  await expect(comments(page)).toHaveCount(1)
  await expect(history(page).first()).toContainText('deleted a comment')
  await expect(page.getByText('Corrected')).toHaveCount(0)
})

test('the history tells what changed, in words', async ({ page, request }) => {
  const { admin, path } = await project(request, 'HIST', 'History project')
  const item = await admin('POST', `${path}/work-items`, { title: 'First title', type: 'WORK_ITEM' })
  await admin('PATCH', `${path}/work-items/${item.id}/status`, { newStatus: 'IN_PROGRESS' })
  await admin('PUT', `${path}/work-items/${item.id}`, { title: 'Second title' })
  for (let i = 0; i < 20; i++) await admin('PUT', `${path}/work-items/${item.id}`, { estimationPoints: i + 1 })
  await open(page, RAVI, `${path}/history`)
  await expect(history(page)).toHaveCount(20)
  await button(page, 'Show older').click()
  await expect(history(page).filter({ hasText: 'Title: First title to Second title' })).toHaveCount(1)
  await expect(history(page).filter({ hasText: 'Status: Backlog to In progress' })).toHaveCount(1)
  await expect(history(page).filter({ hasText: 'created project HIST' })).toHaveCount(1)
  await expect(page.getByText('IN_PROGRESS')).toHaveCount(0)
})

test('people appear by name everywhere, and a former member too', async ({ page, request }) => {
  const { admin, path } = await project(request, 'NAMES', 'Names project')
  const item = await admin('POST', `${path}/work-items`, { title: 'Whose is it', type: 'WORK_ITEM', assigneeEmpId: 'EM000004' })
  const { id } = await admin('POST', `${path}/members`, { empId: 'EM000003', role: 'VIEWER' })
  await admin('DELETE', `${path}/members/${id}`)
  await open(page, RAVI, `${path}/work-items/${item.id}`)
  await expect(page.getByText('Ravi Iyer (you)')).toBeVisible()
  await page.getByText('Mention a member').click()
  await button(page, 'Kiran Shah').click()
  await expect(page.getByLabel('Add a comment')).toBeFocused()
  await expect(page.getByLabel('Add a comment')).toHaveValue('@EM000002 ')
  await page.keyboard.type('please look')
  await button(page, 'Comment').click()
  await expect(comments(page)).toContainText('Ravi Iyer (you)')
  await expect(comments(page)).toContainText('@Kiran Shah please look')
  await expect(history(page).filter({ hasText: 'Kiran Shah created' })).toHaveCount(1)
  await page.goto(`${path}/history`)
  await expect(history(page).filter({ hasText: 'Kiran Shah added Noor Khan as viewer' })).toHaveCount(1)
  await expect(history(page).filter({ hasText: 'Kiran Shah removed Noor Khan' })).toHaveCount(1)
  for (const tab of ['history', 'work-items', '']) {
    await page.goto(`${path}/${tab}`)
    await expect(page.getByRole('main')).toContainText(/Kiran Shah|Ravi Iyer/)
    await expect(page.getByRole('main').getByText(/^(?!.*\().*EM0/)).toHaveCount(0)
  }
  await open(page, KIRAN, '/notifications')
  await expect(notes(page).first()).toContainText('Ravi Iyer: Whose is it')
})

test('without names the ids are shown', async ({ page, request }) => {
  const { path } = await project(request, 'IDS', 'Ids project')
  await page.route(`${BACKEND}${path}/members/people`, (route) => route.fulfill({ status: 500, body: 'oops', headers: { 'Access-Control-Allow-Origin': '*' } }))
  await open(page, RAVI, path)
  await expect(page.getByRole('definition').filter({ hasText: 'EM000002' })).toBeVisible()
})

test('a notification is counted, leads to the item and is then read', async ({ page, request }) => {
  const { admin, path } = await project(request, 'NOTE', 'Note project')
  const ravi = await apiAs(request, RAVI)
  await ravi('PATCH', '/notifications/read-all')
  const item = await admin('POST', `${path}/work-items`, { title: 'Look here', type: 'WORK_ITEM', assigneeEmpId: 'EM000004' })
  await admin('POST', `${path}/work-items/${item.id}/comments`, { content: 'Please check @EM000004' })
  const { unreadCount } = await ravi('GET', '/notifications/unread-count')
  expect(unreadCount).toBeGreaterThan(1)

  await open(page, RAVI, '/')
  await page.getByRole('link', { name: `Notifications ${unreadCount} unread` }).click()
  await page.getByLabel('Show').selectOption('Unread')
  await expect(notes(page)).toHaveCount(unreadCount)
  await notes(page).first().getByRole('button').click()
  await expect(page).toHaveURL(`${path}/work-items/${item.id}`)
  await expect(page.getByRole('link', { name: `Notifications ${unreadCount - 1} unread` })).toBeVisible()
  await page.goto('/notifications')
  await button(page, 'Mark all as read').click()
  await expect(page.getByRole('link', { name: 'Notifications', exact: true })).toBeVisible()
  await expect(page.locator('.unread')).toHaveCount(0)
})

test('a failing notification count does not disturb the page', async ({ page }) => {
  await page.route(`${BACKEND}/notifications/unread-count`, (route) => route.fulfill({ status: 500, body: 'oops', headers: { 'Access-Control-Allow-Origin': '*' } }))
  await open(page, KIRAN, '/projects')
  await expect(page.getByRole('heading', { name: 'Projects' })).toBeVisible()
  await expect(page.getByRole('alert')).toHaveCount(0)
  await expect(page).toHaveTitle('Projects, WorkTrack')
})
