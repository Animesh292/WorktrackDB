import { expect, test, type Page } from '@playwright/test'
import { open } from './fixtures'
import { project } from './work'

const KIRAN = 'kiran@worktrack.test'
const RAVI = 'ravi@worktrack.test'
const dialog = (page: Page) => page.getByRole('dialog')
const button = (page: Page, name: string) => page.getByRole('button', { name, exact: true })
const items = (page: Page) => page.getByRole('list', { name: 'Items of this sprint' }).getByRole('listitem')

test('a sprint is planned, started, completed, and the rest moves to the next one', async ({ page, request }) => {
  const { admin, path } = await project(request, 'SPR', 'Sprint project')
  const ids: number[] = []
  for (const title of ['Finished work', 'Unfinished work', 'Left out']) ids.push((await admin('POST', `${path}/work-items`, { title, type: 'WORK_ITEM', estimationPoints: 3 })).id)
  const next = await admin('POST', `${path}/sprints`, { name: 'Sprint 2', startDate: '2030-02-01', endDate: '2030-02-14' })

  await open(page, KIRAN, `${path}/sprints`)
  await button(page, 'New sprint').click()
  await dialog(page).getByLabel('Name').fill('Sprint 1')
  await dialog(page).getByLabel('Goal').fill('Ship the first version')
  await dialog(page).getByLabel('First day').fill('2026-12-20')
  await dialog(page).getByLabel('Last day').fill('2030-01-14')
  await button(page, 'Create sprint').click()
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Sprint 1')

  await button(page, 'Add items').click()
  await expect(dialog(page).getByRole('checkbox')).toHaveCount(3)
  for (const key of [/SPR-1/, /SPR-2/, /SPR-3/]) await dialog(page).getByRole('checkbox', { name: key }).check()
  await button(page, 'Add 3 items').click()
  await expect(items(page)).toHaveCount(3)
  await button(page, 'Take SPR-3 out of the sprint').click()
  await expect(items(page)).toHaveCount(2)

  await button(page, 'Start sprint').click()
  await dialog(page).getByRole('button', { name: 'Start sprint' }).click()
  await expect(page.getByText('days left')).toBeVisible()
  for (const newStatus of ['IN_PROGRESS', 'COMPLETED']) await admin('PATCH', `${path}/work-items/${ids[0]}/status`, { newStatus })
  await page.reload()
  await expect(page.getByText('1 of 2 items completed. 3 of 6 points.')).toBeVisible()
  await expect(page.getByRole('progressbar')).toHaveAttribute('aria-valuenow', '50')

  await button(page, 'Complete sprint').click()
  await dialog(page).getByLabel('Move the 1 unfinished item to').selectOption('Sprint 2')
  await dialog(page).getByRole('button', { name: 'Complete sprint' }).click()
  await expect(page.getByText('1 unfinished went to another sprint')).toBeVisible()
  await expect(button(page, 'Add items')).toBeHidden()
  await page.getByRole('link', { name: 'another sprint' }).click()
  await expect(page).toHaveURL(`${path}/sprints/${next.id}`)
  await expect(items(page)).toContainText(['Unfinished work'])
  await page.getByRole('link', { name: 'Unfinished work' }).click()
  await expect(page.getByRole('region', { name: 'Facts' }).getByRole('link', { name: 'Sprint 2' })).toBeVisible()
  await page.getByRole('list', { name: 'History' }).getByRole('link', { name: 'Sprint 2' }).first().click()
  await expect(page).toHaveURL(`${path}/sprints/${next.id}`)
})

test('a second sprint cannot start and a sprint can be cancelled', async ({ page, request }) => {
  const { admin, path } = await project(request, 'TWO', 'Two sprints')
  const dates = { startDate: '2030-01-01', endDate: '2030-01-14' }
  const first = await admin('POST', `${path}/sprints`, { name: 'Running', ...dates })
  const second = await admin('POST', `${path}/sprints`, { name: 'Waiting', ...dates })
  await admin('POST', `${path}/sprints/${first.id}/start`)
  await open(page, KIRAN, `${path}/sprints/${second.id}`)
  await button(page, 'Start sprint').click()
  await dialog(page).getByRole('button', { name: 'Start sprint' }).click()
  await expect(dialog(page).getByRole('alert')).toContainText('already has an active sprint')
  await button(page, 'Not now').click()
  await button(page, 'Edit').click()
  await dialog(page).getByLabel('Name').fill('Waiting longer')
  await button(page, 'Save').click()
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Waiting longer')
  await button(page, 'Cancel sprint').click()
  await dialog(page).getByRole('button', { name: 'Cancel sprint' }).click()
  await expect(page.getByText('Cancelled', { exact: true })).toBeVisible()
  await expect(page.getByRole('main').getByRole('button')).toHaveText(['Hide']) // of the next steps of the project
})

test('a contributor sees sprints without changing them', async ({ page, request }) => {
  const { admin, path } = await project(request, 'SEE', 'See sprints')
  const sprint = await admin('POST', `${path}/sprints`, { name: 'Visible', startDate: '2030-01-01', endDate: '2030-01-14' })
  await admin('POST', `${path}/sprints/${sprint.id}/start`)
  await open(page, RAVI, `${path}/sprints`)
  await expect(button(page, 'New sprint')).toBeHidden()
  await expect(page.getByRole('list', { name: 'All sprints' }).getByRole('listitem')).toHaveCount(0) // the running one stands above, once
  await page.getByRole('link', { name: /^Visible Active/ }).click()
  await expect(page.getByText('Nothing is planned for this sprint yet.')).toBeVisible()
  await expect(page.getByRole('main').getByRole('button')).toHaveCount(0)
})
