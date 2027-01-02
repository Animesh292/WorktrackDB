import { expect, test, type Locator, type Page } from '@playwright/test'
import { open } from './fixtures'
import { apiAs, project } from './work'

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
  await expect(page.getByText('Drag cards from stage to stage')).toBeVisible()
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
  await page.getByLabel('Due date of the new card').fill('2026-12-01')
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
  await page.getByRole('link', { name: 'Open the plan' }).click()
  await button(page, 'New sprint').click()
  const dialog = page.getByRole('dialog')
  await dialog.getByLabel('Name').fill('Sprint 1')
  await dialog.getByLabel('First day').fill('2030-01-01')
  await dialog.getByLabel('Last day').fill('2030-01-14')
  await button(page, 'Create sprint').click()
  await expect(dialog).toBeHidden()
  await expect(lane(page, 'Sprint 1')).toBeVisible()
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

test('a card is edited where it lies, and leads to its page and back to the same view', async ({ page, request }) => {
  const { admin, path } = await project(request, 'INPL', 'Edit in place')
  const item = await admin('POST', `${path}/work-items`, { title: 'Rough idea', type: 'WORK_ITEM', dueDate: '2030-01-01' })
  await open(page, KIRAN, `${path}/work-items?view=plan`)
  await button(page, 'Edit INPL-1').click()
  const form = page.getByRole('form', { name: 'Edit INPL-1' })
  await expect(form.getByLabel('Title')).toBeFocused()
  await form.getByLabel('Title').fill('Clear task')
  await form.getByLabel('Priority').selectOption('High')
  await form.getByLabel('Due').fill('')
  await form.getByLabel('Points').fill('1')
  await form.getByLabel('Assignee').selectOption('Ravi Iyer')
  await form.getByRole('button', { name: 'Save' }).click()
  await expect(form).toBeHidden()
  await expect(card(page, 'Clear task')).toContainText(/High.*No deadline.*1 pt.*Ravi Iyer/)
  expect(await admin('GET', `${path}/work-items/${item.id}`)).toMatchObject({ title: 'Clear task', priority: 'HIGH', assigneeEmpId: 'EM000004', estimationPoints: 1, dueDate: null })

  // Escape changes nothing
  await page.getByRole('button', { name: /change the assignee of INPL-1/ }).click()
  await expect(form.getByLabel('Assignee')).toBeFocused()
  await form.getByLabel('Title').fill('Lost')
  await page.keyboard.press('Escape')
  await expect(card(page, 'Clear task')).toBeVisible()

  await page.getByRole('link', { name: 'Clear task' }).click()
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Clear task')
  await page.getByRole('link', { name: 'Back to plan' }).click()
  await expect(page).toHaveURL(`${path}/work-items?view=plan`)
  await page.goto(`${path}/work-items/${item.id}`)
  await page.getByRole('link', { name: 'Back to work' }).click()
  await expect(card(page, 'Clear task')).toBeVisible()
})

test('the guide leads from an empty project to a running sprint with a team', async ({ page, request }) => {
  const admin = await apiAs(request, KIRAN)
  const { projectId } = await admin('POST', '/projects', { projectKey: 'GUIDE', name: 'First project', workspaceId: 1, deptId: 'D1' })
  await open(page, KIRAN, `/projects/${projectId}`)
  const guide = page.getByRole('region', { name: 'Next steps' })
  const dialog = page.getByRole('dialog')
  const next = (name: string) => guide.getByRole('link', { name, exact: true }).last().click()
  await next('Add people')
  await dialog.getByLabel(/Everybody/).check()
  await button(page, 'Add 2 people').click()
  await next('Add cards')
  await lane(page, 'Backlog').getByRole('button', { name: 'Add a card' }).click()
  for (const title of ['One', 'Two', 'Three']) {
    await page.getByLabel('Title of the new card').fill(title)
    await page.keyboard.press('Enter')
    await expect(card(page, title)).toBeVisible()
    await expect(page.getByLabel('Title of the new card')).toHaveValue('')
  }
  await next('Create a sprint')
  await dialog.getByLabel('Name').fill('Sprint 1')
  await dialog.getByLabel('First day').fill('2030-01-01')
  await dialog.getByLabel('Last day').fill('2030-01-14')
  await button(page, 'Create sprint').click()
  await expect(guide.getByRole('link', { name: 'Drag cards into the sprint' })).toBeVisible()
  for (const title of ['One', 'Two', 'Three']) {
    await expect(card(page, title)).toHaveClass(/movable/)
    await drag(page, card(page, title), lane(page, 'Sprint 1'))
    await page.mouse.up()
    await expect(titles(page, 'Sprint 1').filter({ hasText: title })).toBeVisible()
  }
  await expect(lane(page, 'Sprint 1')).toContainText('3 unassigned')

  // A person is dragged onto a card, and the rest is shared out
  await expect(card(page, 'One')).toHaveClass(/movable/)
  // The people stay in view while the page scrolls down to the card
  await card(page, 'One').evaluate((e) => e.scrollIntoView({ block: 'center' }))
  await expect(page.getByRole('group', { name: 'People' })).toBeInViewport({ ratio: 1 })
  await drag(page, page.getByRole('group', { name: 'People' }).getByText('Ravi Iyer'), card(page, 'One'))
  await page.mouse.up()
  await expect(card(page, 'One')).toContainText('Ravi Iyer')
  await next('Assign people')
  await dialog.getByRole('button', { name: 'Share out unassigned cards' }).click()
  await dialog.getByLabel('Assignee of GUIDE-2').selectOption('Noor Khan')
  await dialog.getByRole('button', { name: 'Save 2 changes' }).click()
  await expect(dialog).toBeHidden()
  await expect(card(page, 'Two')).toContainText('Noor Khan')
  await expect(lane(page, 'Sprint 1')).not.toContainText('unassigned')

  await next('Start project')
  await dialog.getByRole('button', { name: 'Start project' }).click()
  await next('Start sprint')
  await dialog.getByRole('button', { name: 'Start sprint' }).click()
  await expect(lane(page, 'Sprint 1')).toContainText('Active')
  await expect(guide).toBeHidden()
  await page.goto(`/projects/${projectId}/members`)
  await expect(page.getByRole('link', { name: /^[1-9] open card/ })).not.toHaveCount(0)
})

test('forms stay inside their column, and a long choice inside its field', async ({ page, request }) => {
  const { admin, path } = await project(request, 'WIDE', 'Long words')
  await admin('POST', `${path}/work-items`, { title: 'Build a working model running on a KNN model to see the future predictions of cities based on the data of previous years', type: 'MISSION' })
  const item = await admin('POST', `${path}/work-items`, { title: 'Small', type: 'WORK_ITEM' })
  await open(page, KIRAN, `${path}/work-items?view=plan`)
  for (const view of ['plan', 'board']) {
    await page.goto(`${path}/work-items?view=${view}`)
    await lane(page, 'Backlog').getByRole('button', { name: 'Add a card' }).click()
    await button(page, 'Edit WIDE-2').click()
    for (const field of await lane(page, 'Backlog').locator('select, input').all()) {
      const [inner, outer] = [(await field.boundingBox())!, (await lane(page, 'Backlog').boundingBox())!]
      expect(inner.x + inner.width).toBeLessThanOrEqual(outer.x + outer.width)
    }
  }
  await page.goto(`${path}/work-items/${item.id}`)
  await button(page, 'Edit').click()
  const field = page.getByLabel('Belongs to')
  await field.selectOption({ index: 1 })
  await field.click()
  const option = (await field.getByRole('option').nth(1).boundingBox())!
  expect(await field.getByRole('option').nth(1).evaluate((e) => e.scrollWidth - e.clientWidth)).toBeLessThanOrEqual(0)
  expect(option.height).toBeGreaterThan(60) // on several lines
  expect(option.width).toBeLessThanOrEqual((await field.boundingBox())!.width)
})
