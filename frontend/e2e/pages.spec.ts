import AxeBuilder from '@axe-core/playwright'
import { expect, test, type Page } from '@playwright/test'
import { open } from './fixtures'
import { project } from './work'

async function check(page: Page, path: string) {
  await page.goto(path)
  await expect(page.getByText('Loading')).toHaveCount(0)
  await page.waitForLoadState('networkidle')
  const { violations } = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21aa', 'wcag22aa']).analyze()
  expect.soft(violations.map((v) => `${v.id}: ${v.nodes.map((n) => n.target.join(' ')).join(', ')}`), path).toEqual([])
}

for (const colorScheme of ['light', 'dark'] as const) test(`no page breaks a WCAG 2.2 AA rule that can be tested automatically, and every page fits a phone, ${colorScheme}`, async ({ page, request }) => {
  await page.emulateMedia({ colorScheme })
  test.setTimeout(90_000)
  const { admin, path } = await project(request, colorScheme === 'light' ? 'AXE' : 'AXD', 'Accessible project')
  const item = await admin('POST', `${path}/work-items`, { title: 'Readable for everyone', type: 'WORK_ITEM', assigneeEmpId: 'EM000004', dueDate: '2026-12-01' })
  await admin('PATCH', `${path}/work-items/${item.id}/status`, { newStatus: 'IN_PROGRESS' })
  await admin('PATCH', `${path}/work-items/${item.id}/status`, { newStatus: 'BLOCKED' })
  await admin('POST', `${path}/work-items/${item.id}/comments`, { content: 'For @EM000004' })
  const sprint = await admin('POST', `${path}/sprints`, { name: 'Sprint', startDate: '2026-12-01', endDate: '2030-01-14' })
  await admin('POST', `${path}/sprints/${sprint.id}/work-items`, { workItemIds: [item.id] })
  await admin('POST', `${path}/sprints/${sprint.id}/start`)

  for (const address of ['/login', '/register', '/registration']) await check(page, address)
  await open(page, 'kiran@worktrack.test', '/')
  const pages = ['/', '/projects', path, `${path}/work-items`, `${path}/work-items?view=plan`, `${path}/work-items?view=list`, `${path}/work-items/${item.id}`, `${path}/sprints`, `${path}/sprints/${sprint.id}`, `${path}/members`, `${path}/history`, '/audit-log', '/departments', '/departments/1/D1', '/workspaces/1', '/work', '/people', '/people/employees', '/notifications', '/change-password', '/nowhere']
  for (const address of pages) await check(page, address)
  await open(page, 'asha@worktrack.test', '/')
  const organisation = ['/departments', '/departments/1/D1', '/departments/2/D1', '/workspaces/1', '/workspaces/2', '/audit-log']
  for (const address of organisation) await check(page, address)
  for (const [address, button] of [['/departments', 'New workspace'], ['/departments', 'New department'], ['/workspaces/2', 'Add Admin']] as const) {
    await page.goto(address)
    await page.getByRole('button', { name: button }).click()
    expect.soft((await new AxeBuilder({ page }).include('dialog').analyze()).violations.map((v) => v.id), button).toEqual([])
  }
  await page.setViewportSize({ width: 360, height: 740 })
  for (const address of organisation) {
    await page.goto(address)
    await page.waitForLoadState('networkidle')
    expect.soft(await page.evaluate(() => document.documentElement.scrollWidth), address).toBeLessThanOrEqual(360)
  }
  await page.setViewportSize({ width: 1280, height: 720 })
  await open(page, 'kiran@worktrack.test', '/')
  await page.goto(`${path}/work-items`)
  await page.getByRole('button', { name: 'New item' }).click()
  expect.soft((await new AxeBuilder({ page }).include('dialog').analyze()).violations.map((v) => v.id)).toEqual([])
  await page.goto('/projects')
  await page.getByRole('button', { name: 'New project' }).click()
  expect.soft((await new AxeBuilder({ page }).include('dialog').analyze()).violations.map((v) => `${v.id}: ${v.nodes.map((n) => n.target.join(' ')).join(', ')}`)).toEqual([])

  await page.setViewportSize({ width: 360, height: 740 })
  for (const address of pages) {
    await page.goto(address)
    await page.waitForLoadState('networkidle')
    expect.soft(await page.evaluate(() => document.documentElement.scrollWidth), address).toBeLessThanOrEqual(360)
  }
})

test('colours and the menu stay as the person set them', async ({ page }) => {
  await page.emulateMedia({ colorScheme: 'light' })
  await page.setViewportSize({ width: 1600, height: 900 })
  await open(page, 'kiran@worktrack.test', '/')
  const background = () => page.evaluate(() => getComputedStyle(document.body).backgroundColor)
  const light = await background()
  await page.getByRole('button', { name: 'Colours: As this device' }).click()
  await page.getByRole('button', { name: 'Colours: Light' }).click()
  await expect(page.getByRole('button', { name: 'Colours: Dark' })).toBeVisible()
  await expect.poll(background).not.toBe(light)
  const menu = page.getByRole('button', { name: 'Menu with names' })
  await expect(menu).toHaveAttribute('aria-expanded', 'true')
  await menu.click()
  await page.reload()
  await expect(menu).toHaveAttribute('aria-expanded', 'false')
  await expect(page.getByRole('link', { name: 'Projects', exact: true })).toBeVisible()
  expect(await background()).not.toBe(light)
})
