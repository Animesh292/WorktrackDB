import { expect, test, type Page } from '@playwright/test'
import { open } from './fixtures'
import { project } from './work'

const KIRAN = 'kiran@worktrack.test'
const RAVI = 'ravi@worktrack.test'
const dialog = (page: Page) => page.getByRole('dialog')
const button = (page: Page, name: string) => page.getByRole('button', { name, exact: true })
const here = (page: Page) => page.locator('[aria-current=step]')
const list = (page: Page) => page.getByRole('list', { name: 'Work items', exact: true }).getByRole('listitem')

test('an item travels from creation over review to completion', async ({ page, request }) => {
  const { path } = await project(request, 'FLOW', 'Flow project')
  await open(page, KIRAN, `${path}/work-items`)
  await expect(page.getByText('Create the first item')).toBeVisible()
  await button(page, 'New item').click()
  await dialog(page).getByLabel('Title').fill('Print the <i>invoice</i>')
  await dialog(page).getByLabel('Priority').selectOption('High')
  await dialog(page).getByLabel('Assignee').selectOption({ label: 'EM000004, Contributor' })
  await dialog(page).getByLabel('Estimate').fill('0')
  await dialog(page).getByLabel('Due date').fill('2030-05-01')
  await button(page, 'Create item').click()
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Print the <i>invoice</i>')
  await expect(here(page)).toHaveText('Backlog')
  await expect(page.getByText('0 points')).toBeVisible()
  const address = page.url()

  await open(page, RAVI, address)
  await expect(button(page, 'Cancel item')).toBeHidden()
  await button(page, 'Mark as ready').click()
  await expect(here(page)).toHaveText('Ready')
  await button(page, 'Start').click()
  await expect(here(page)).toHaveText('In progress')
  await expect(button(page, 'Complete')).toBeHidden()
  await button(page, 'Mark as blocked').click()
  await expect(here(page)).toHaveText('Blocked')
  await button(page, 'Continue').click()
  await button(page, 'Send to review').click()
  await expect(here(page)).toHaveText('In review')
  await expect(button(page, 'Approve and complete')).toBeHidden()

  await open(page, KIRAN, address)
  await button(page, 'Approve and complete').click()
  await expect(here(page)).toHaveText('Completed')
  await button(page, 'Cancel item').click()
  await button(page, 'Keep it').click()
  await expect(here(page)).toHaveText('Completed')
  await button(page, 'Cancel item').click()
  await dialog(page).getByRole('button', { name: 'Cancel item' }).click()
  await expect(page.getByText('Cancelled', { exact: true })).toBeVisible()
  await button(page, 'Reopen').click()
  await expect(here(page)).toHaveText('Backlog')
})

test('editing keeps the change of somebody else and can empty a field', async ({ page, request }) => {
  const { admin, path, projectId } = await project(request, 'EDIT', 'Edit project')
  const item = await admin('POST', `${path}/work-items`, { title: 'Old title', type: 'WORK_ITEM', description: 'Old text', estimationPoints: 5, dueDate: '2030-01-01', assigneeEmpId: 'EM000004' })
  await open(page, RAVI, `/projects/${projectId}/work-items/${item.id}`)
  await button(page, 'Edit').click()
  await admin('PUT', `${path}/work-items/${item.id}`, { description: 'Text of somebody else' })
  await dialog(page).getByLabel('Title').fill('New title')
  await dialog(page).getByLabel('Due date').fill('')
  await dialog(page).getByLabel('Estimate').fill('')
  await button(page, 'Save').click()
  await expect(dialog(page)).toBeHidden()
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('New title')
  await expect(page.getByText('Text of somebody else')).toBeVisible()
  await expect(page.getByText('Not set')).toBeVisible()
  await expect(page.getByText('None', { exact: true })).toBeVisible()
})

test('a step that is no longer possible is explained and the page shows the new state', async ({ page, request }) => {
  const { admin, path, projectId } = await project(request, 'RACE', 'Race project')
  const item = await admin('POST', `${path}/work-items`, { title: 'Contested', type: 'WORK_ITEM' })
  await open(page, KIRAN, `/projects/${projectId}/work-items/${item.id}`)
  await expect(button(page, 'Mark as ready')).toBeVisible()
  await admin('PATCH', `${path}/work-items/${item.id}/status`, { newStatus: 'IN_PROGRESS' })
  await admin('PATCH', `${path}/work-items/${item.id}/status`, { newStatus: 'IN_REVIEW' })
  await button(page, 'Mark as ready').click()
  await expect(page.getByRole('alert')).toBeVisible()
  await expect(here(page)).toHaveText('In review')
})

test('items are found, filtered and keep the filter after a reload', async ({ page, request }) => {
  const { admin, path } = await project(request, 'FIND', 'Find project')
  for (const body of [
    { title: 'Payment page', type: 'WORK_ITEM', priority: 'HIGH', assigneeEmpId: 'EM000004' },
    { title: 'Payment fails on weekends', type: 'DEFECT', priority: 'CRITICAL' },
    { title: 'Late report', type: 'WORK_ITEM', dueDate: '2026-12-01' },
  ]) await admin('POST', `${path}/work-items`, body)
  await open(page, RAVI, `${path}/work-items`)
  await expect(list(page)).toHaveCount(3)
  await page.getByLabel('Search').fill('payment')
  await page.keyboard.press('Enter')
  await expect(list(page)).toHaveCount(2)
  await page.getByLabel('Type').selectOption('Defect')
  await expect(list(page)).toHaveCount(1)
  await page.reload()
  await expect(list(page)).toContainText(['Payment fails on weekends'])
  await expect(page.getByLabel('Search')).toHaveValue('payment')
  await page.goto(`${path}/work-items?assignee=none&overdue=true`)
  await expect(list(page)).toContainText(['Late report'])
  await page.goto(`${path}/work-items?assignee=EM000004`)
  await expect(list(page)).toContainText(['Payment page'])
  // A made-up value in the address is ignored
  await page.goto(`${path}/work-items?status=NONSENSE&sort=password&page=-3`)
  await expect(list(page)).toHaveCount(3)
})

test('more than one page of items', async ({ page, request }) => {
  const { admin, path } = await project(request, 'MANY', 'Many items')
  for (let i = 1; i <= 21; i++) await admin('POST', `${path}/work-items`, { title: `Item ${i}`, type: 'WORK_ITEM' })
  await open(page, RAVI, `${path}/work-items?sort=itemNumber,desc`)
  await expect(list(page)).toHaveCount(20)
  await button(page, 'Next').click()
  await expect(list(page)).toHaveCount(1)
  await expect(page.getByText('Page 2 of 2')).toBeVisible()
  await page.goBack()
  await expect(list(page)).toHaveCount(20)
})

test('parts belong to an item, with only the types that fit', async ({ page, request }) => {
  const { admin, path, projectId } = await project(request, 'TREE', 'Tree project')
  const mission = await admin('POST', `${path}/work-items`, { title: 'Reach new cities', type: 'MISSION' })
  await open(page, KIRAN, `/projects/${projectId}/work-items/${mission.id}`)
  await button(page, 'Add a part').click()
  await expect(dialog(page).getByLabel('Type').getByRole('option')).toHaveText(['Capability', 'User outcome', 'Work item', 'Discovery', 'Checkpoint'])
  await dialog(page).getByLabel('Type').selectOption('Checkpoint')
  await dialog(page).getByLabel('Title').fill('First city open')
  await button(page, 'Create item').click()
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('First city open')
  await expect(page.getByRole('heading', { name: 'Parts of this item' })).toBeHidden()
  await page.getByRole('link', { name: 'TREE-1 Reach new cities' }).click()
  await expect(page.getByRole('list', { name: 'Parts' }).getByRole('listitem')).toContainText(['First city open'])

  await page.goto(`${path}/work-items`)
  await button(page, 'New item').click()
  await dialog(page).getByLabel('Title').fill('Find an office')
  await dialog(page).getByLabel('Belongs to').selectOption({ label: 'TREE-1 Reach new cities' })
  await button(page, 'Create item').click()
  await expect(page.getByRole('link', { name: 'TREE-1 Reach new cities' })).toBeVisible()
})

test('an assignee is set and removed', async ({ page, request }) => {
  const { admin, path, projectId } = await project(request, 'WHO', 'Who project')
  const item = await admin('POST', `${path}/work-items`, { title: 'Somebody do this', type: 'WORK_ITEM' })
  await open(page, KIRAN, `/projects/${projectId}/work-items/${item.id}`)
  for (const [choice, shown] of [['EM000004, Contributor', 'EM000004'], ['Nobody', 'Nobody']] as const) {
    await button(page, 'Change assignee').click()
    await dialog(page).getByLabel('Assignee').selectOption({ label: choice })
    await button(page, 'Save').click()
    await expect(dialog(page)).toBeHidden()
    await expect(page.getByRole('region', { name: 'Facts' })).toContainText(`Assignee${shown}`)
  }
})

test('a viewer and a closed project offer no changes', async ({ page, request }) => {
  const { admin, path, projectId } = await project(request, 'READ', 'Read project', 'VIEWER')
  const item = await admin('POST', `${path}/work-items`, { title: 'Look at me', type: 'WORK_ITEM' })
  const quiet = async () => {
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Look at me')
    await expect(page.getByRole('main').getByRole('button')).toHaveCount(0)
    await page.goto(`${path}/work-items`)
    await expect(list(page)).toHaveCount(1)
    await expect(button(page, 'New item')).toBeHidden()
  }
  await open(page, RAVI, `/projects/${projectId}/work-items/${item.id}`)
  await quiet()
  await admin('PATCH', `${path}/status`, { newStatus: 'COMPLETED' })
  await open(page, KIRAN, `/projects/${projectId}/work-items/${item.id}`)
  await quiet()
  await page.goto(`${path}/work-items/999999`)
  await expect(page.getByRole('heading', { name: 'This item cannot be shown' })).toBeVisible()
})
