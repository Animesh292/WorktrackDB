import { expect, test, type Locator, type Page } from '@playwright/test'
import { open } from './fixtures'
import { project } from './work'

const KIRAN = 'kiran@worktrack.test'
const RAVI = 'ravi@worktrack.test'
const lane = (page: Page, name: string) => page.getByRole('region', { name, exact: true })
const cards = (page: Page, name: string) => page.getByRole('list', { name: `Cards in ${name}`, exact: true }).getByRole('listitem')
const card = (page: Page, title: string) => page.getByRole('listitem').filter({ has: page.getByRole('link', { name: title, exact: true }) })
const button = (page: Page, name: string) => page.getByRole('button', { name, exact: true })
const titles = (page: Page, name: string) => cards(page, name).getByRole('link')

/** With the real mouse. `y` is the share of the height of the target. */
async function drag(page: Page, from: Locator, to: Locator, y = 0.5) {
  await from.scrollIntoViewIfNeeded()
  const a = (await from.boundingBox())!
  await page.mouse.move(a.x + 20, a.y + 12)
  await page.mouse.down()
  await page.mouse.move(a.x + 32, a.y + 22, { steps: 3 })
  const b = (await to.boundingBox())!
  await page.mouse.move(b.x + b.width / 2, b.y + b.height * y, { steps: 8 })
}

test.use({ viewport: { width: 1600, height: 1000 } })

test('cards are written, dragged to another stage and put in order, and it stays so', async ({ page, request }) => {
  const { admin, path } = await project(request, 'KAN', 'Board project')
  await open(page, KIRAN, `${path}/work-items`)
  await expect(page.getByText('A work item is one piece of work')).toBeVisible()
  await lane(page, 'Backlog').getByRole('button', { name: 'Add a card' }).click()
  for (const title of ['One', 'Two', 'Three']) {
    await page.getByLabel('Title of the new card').fill(title)
    await page.keyboard.press('Enter')
    await expect(card(page, title)).toBeVisible()
    await expect(page.getByLabel('Title of the new card')).toHaveValue('')
  }
  await button(page, 'Close').click()
  await expect(titles(page, 'Backlog')).toHaveText(['One', 'Two', 'Three'])

  // Up and down
  await drag(page, card(page, 'Three'), card(page, 'One'), 0.2)
  await page.mouse.up()
  await expect(titles(page, 'Backlog')).toHaveText(['Three', 'One', 'Two'])
  await expect(page.getByText('KAN-3 is now in Backlog, place 1')).toBeAttached()
  await page.reload()
  await expect(titles(page, 'Backlog')).toHaveText(['Three', 'One', 'Two'])

  // To another stage, and to a place in it
  await drag(page, card(page, 'Two'), lane(page, 'Ready'))
  await page.mouse.up()
  await expect(titles(page, 'Ready')).toHaveText(['Two'])
  await expect(page.getByText('KAN-2 is now in Ready')).toBeAttached()
  await drag(page, card(page, 'Three'), card(page, 'Two'), 0.9)
  await page.mouse.up()
  await expect(titles(page, 'Ready')).toHaveText(['Two', 'Three'])
  await expect(page.getByText('KAN-3 is now in Ready')).toBeAttached()

  // A stage that is not possible is shut, and Escape stops the dragging
  await drag(page, card(page, 'One'), lane(page, 'In review'))
  await expect(lane(page, 'In review')).toHaveClass(/lane-shut/)
  await page.mouse.up()
  await drag(page, card(page, 'One'), lane(page, 'Ready'))
  await page.keyboard.press('Escape')
  await page.mouse.up()
  await expect(titles(page, 'Backlog')).toHaveText(['One'])
  await page.reload()
  await expect(titles(page, 'Backlog')).toHaveText(['One'])
  await expect(titles(page, 'Ready')).toHaveText(['Two', 'Three'])
  const { content } = await admin('GET', `${path}/work-items?status=READY&sort=boardPosition,asc`)
  expect(content.map((i: { title: string }) => i.title)).toEqual(['Two', 'Three'])
})

test('a blank card is dragged to where the work belongs', async ({ page, request }) => {
  const { path } = await project(request, 'BLANK', 'Blank cards')
  await open(page, KIRAN, `${path}/work-items`)
  await drag(page, page.getByRole('button', { name: /^Defect/ }), lane(page, 'In progress'))
  await expect(lane(page, 'Completed')).toHaveClass(/lane-shut/)
  await page.mouse.up()
  await expect(page.getByLabel('Type of the new card')).toHaveValue('DEFECT')
  await page.getByLabel('Title of the new card').fill('Login fails')
  await page.getByLabel('Priority of the new card').selectOption('Critical')
  await page.getByLabel('Due (optional)').fill('2026-12-01')
  await button(page, 'Add card').click()
  await expect(cards(page, 'In progress')).toContainText(['Login fails'])
  await expect(card(page, 'Login fails').locator('.heat-burning')).toContainText(/Defect.*Critical.*overdue/)
  await page.getByText('What the colours mean').click()
  await expect(page.getByText('Look at these first')).toBeVisible()
})

test('work is planned into a sprint and back, with the mouse and without', async ({ page, request }) => {
  const { admin, path } = await project(request, 'PLAN', 'Plan project')
  for (const title of ['Alpha', 'Beta']) await admin('POST', `${path}/work-items`, { title, type: 'WORK_ITEM', estimationPoints: 3 })
  await open(page, KIRAN, `${path}/sprints`)
  await page.getByRole('link', { name: 'Plan them by dragging cards' }).click()
  await button(page, 'New sprint').click()
  const dialog = page.getByRole('dialog')
  await dialog.getByLabel('Name').fill('Sprint 1')
  await dialog.getByLabel('First day').fill('2030-01-01')
  await dialog.getByLabel('Last day').fill('2030-01-14')
  await button(page, 'Create sprint').click()
  await drag(page, card(page, 'Alpha'), lane(page, 'Sprint 1'))
  await page.mouse.up()
  await expect(titles(page, 'Sprint 1')).toHaveText(['Alpha'])
  await expect(lane(page, 'Sprint 1')).toContainText('3 pts')
  await expect(page.getByText('PLAN-1 is now in Sprint 1')).toBeAttached()

  await button(page, 'Move PLAN-2').click()
  await dialog.getByLabel('To').selectOption('Sprint 1')
  await dialog.getByLabel('Place').selectOption('First')
  await dialog.getByRole('button', { name: 'Move' }).click()
  await expect(titles(page, 'Sprint 1')).toHaveText(['Beta', 'Alpha'])
  await expect(page.getByText('Every open item is in a sprint.')).toBeVisible()
  await expect(page.getByText('PLAN-2 is now in Sprint 1')).toBeAttached()
  await drag(page, card(page, 'Alpha'), lane(page, 'Backlog'))
  await page.mouse.up()
  await expect(titles(page, 'Backlog')).toHaveText(['Alpha'])
  await page.reload()
  await expect(titles(page, 'Backlog')).toHaveText(['Alpha'])
  await expect(titles(page, 'Sprint 1')).toHaveText(['Beta'])
})

test('a contributor moves only own cards, by the rules, and arranges nothing', async ({ page, request }) => {
  const { admin, path } = await project(request, 'OWN', 'Own cards')
  await admin('POST', `${path}/work-items`, { title: 'Of Ravi', type: 'WORK_ITEM', assigneeEmpId: 'EM000004' })
  await admin('POST', `${path}/work-items`, { title: 'Of nobody', type: 'WORK_ITEM' })
  await open(page, RAVI, `${path}/work-items`)
  await expect(button(page, 'Move OWN-1')).toBeVisible()
  await expect(button(page, 'Move OWN-2')).toHaveCount(0)
  await expect(page.getByRole('button', { name: /^\+? ?Add a card/ })).toHaveCount(1)
  await drag(page, card(page, 'Of nobody'), lane(page, 'Ready'))
  await page.mouse.up()
  await drag(page, card(page, 'Of Ravi'), lane(page, 'In progress'))
  await expect(lane(page, 'Backlog')).toHaveClass(/lane-shut/)
  await page.mouse.up()
  await expect(titles(page, 'In progress')).toHaveText(['Of Ravi'])
  await expect(titles(page, 'Backlog')).toHaveText(['Of nobody'])
  await expect(card(page, 'Of Ravi')).toHaveClass(/movable/) // the move before is finished
  await drag(page, card(page, 'Of Ravi'), lane(page, 'Completed'))
  await expect(lane(page, 'Completed')).toHaveClass(/lane-shut/)
  await page.mouse.up()
  await page.goto(`${path}/work-items?view=plan`)
  await expect(card(page, 'Of Ravi')).toBeVisible()
  await expect(page.getByRole('button', { name: /^Move / })).toHaveCount(0)
})

test('a move that is refused goes back and says why', async ({ page, request }) => {
  const { admin, path } = await project(request, 'BACK', 'Refused moves')
  const item = await admin('POST', `${path}/work-items`, { title: 'Contested', type: 'WORK_ITEM' })
  await open(page, KIRAN, `${path}/work-items`)
  await expect(card(page, 'Contested')).toBeVisible()
  for (const newStatus of ['IN_PROGRESS', 'IN_REVIEW']) await admin('PATCH', `${path}/work-items/${item.id}/status`, { newStatus })
  await drag(page, card(page, 'Contested'), lane(page, 'Ready'))
  await page.mouse.up()
  await expect(page.getByRole('alert')).toContainText('Invalid status transition')
  await expect(titles(page, 'In review')).toHaveText(['Contested'])
})
