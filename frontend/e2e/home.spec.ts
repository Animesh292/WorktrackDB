import { expect, test, type Page } from '@playwright/test'
import { BACKEND } from './addresses'
import { signIn } from './fixtures'
import { apiAs, projectWithWork } from './work'

test.beforeAll(({ playwright }) => playwright.request.newContext().then(projectWithWork))

const LINE = ['2Backlog', '1Ready', '2In progress', '1In review', '2Completed', '1Blocked']
const stations = (page: Page, name: string) => page.getByRole('list', { name }).getByRole('listitem')

test('Staff see where their own work stands', async ({ page }) => {
  await signIn(page, 'leo@worktrack.test')
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('1 item blocked, 1 overdue')
  await expect(stations(page, 'Your work items by status')).toHaveText(LINE)
  const work = page.getByRole('region', { name: 'Your work' })
  await expect(work.getByRole('listitem')).toContainText(['Connect the payment provider'])
  await work.getByRole('button', { name: 'Overdue' }).click()
  await expect(work.getByRole('listitem')).toContainText(['Speed up the first page'])
  await work.getByRole('button', { name: 'In progress' }).click()
  await expect(work.getByRole('listitem')).toHaveCount(2)
  // Leo cannot approve work, so none waits for Leo
  await work.getByRole('button', { name: 'To review' }).click()
  await expect(work.getByText('Nothing waits for a review.')).toBeVisible()
  await expect(page.getByRole('link', { name: 'Audit log' })).toBeHidden()
  await expect(page.getByRole('button', { name: 'New project' })).toBeHidden()
})

const kpi = (page: Page, name: string) => page.locator('.kpi').filter({ hasText: name })

test('an Admin sees the department', async ({ page }) => {
  await signIn(page, 'mira@worktrack.test')
  await expect(page.getByText('Design, Bengaluru')).toBeVisible()
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('1 project needs attention')
  await expect(kpi(page, 'Blocked or overdue')).toContainText('1 blocked, 1 overdue')
  await expect(kpi(page, 'Work finished')).toContainText('2 of 9 items')
  const projects = page.getByRole('region', { name: 'Projects', exact: true }).getByRole('listitem')
  await expect(projects).toHaveCount(1)
  await expect(projects).toContainText(['Mira Bose'])
  await expect(projects).toContainText(['2 of 9 done'])
  await expect(projects).toContainText(['Stuck work'])
  await expect(page.getByRole('region', { name: 'Open work by person' })).toContainText('Leo Paul')
  await expect(page.getByRole('region', { name: 'Audit log' }).getByRole('listitem')).toHaveCount(4)
  const work = page.getByRole('region', { name: 'Work that needs a push' })
  await work.getByRole('button', { name: 'To review' }).click()
  await work.getByRole('link', { name: 'New empty state for search' }).click()
  await expect(page.getByRole('button', { name: 'Approve and complete' })).toBeVisible()
})

test('a Super-Admin sees everything and can look at one department', async ({ page, request }) => {
  const { projectsByStatus } = await (await apiAs(request, 'asha@worktrack.test'))('GET', '/portfolio/summary')
  await signIn(page, 'asha@worktrack.test')
  await expect(kpi(page, 'Running projects')).toContainText(String(projectsByStatus.ACTIVE))
  await page.getByRole('link', { name: /^View all \d+ departments$/ }).click()
  const design = page.getByRole('region', { name: 'Bengaluru' }).getByRole('listitem').filter({ has: page.getByRole('link', { name: 'Design' }) })
  await expect(design).toHaveText('D3No headDesign+NobodyHead2 of 100 places taken1 open project1 in review1 blocked1 overdue')
  await page.getByRole('link', { name: 'Design' }).click()
  await page.getByRole('link', { name: 'Dashboard' }).click()
  await expect(page).toHaveURL('/?department=1:D3')
  await expect(kpi(page, 'Running projects').locator('.sr-only')).toHaveText('1')
  // Every "View all" keeps the department
  await page.getByRole('link', { name: 'View 1 project' }).click()
  await expect(page.getByLabel('State')).toHaveValue('attention')
  await expect(page.getByLabel('Department')).toHaveValue('1:D3')
  await expect(page.getByRole('link', { name: 'Customer app' })).toBeVisible()
})

test('the charts can be read as a table', async ({ page }) => {
  await signIn(page, 'mira@worktrack.test')
  const flow = page.getByRole('region', { name: 'Work added and finished' })
  await expect(flow.locator('svg').first()).toBeVisible()
  await flow.getByText('Show the 12 weeks as a table').click()
  await expect(flow.getByRole('row').last()).toContainText('92') // 9 added, 2 finished
})

test('every page fits a phone', async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 740 })
  const fits = async () => expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(360)
  for (const path of ['/login', '/register', '/registration']) {
    await page.goto(path)
    await fits()
  }
  for (const email of ['leo@worktrack.test', 'asha@worktrack.test']) {
    await page.goto('/login')
    await signIn(page, email)
    await expect(page.getByRole('heading', { level: 1 })).toContainText(/blocked|attention/)
    await fits()
    await page.getByRole('button', { name: 'Sign out' }).click()
    await expect(page).toHaveURL('/login')
  }
})

test('the project counts finished items, also without estimates', async ({ page }) => {
  await signIn(page, 'leo@worktrack.test')
  await page.getByRole('link', { name: 'Projects', exact: true }).click()
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Projects')
  await page.getByRole('link', { name: 'Customer app' }).click()
  await expect(page.getByText('2 of 9 work items')).toBeVisible()
  await expect(stations(page, 'Work items of this project by status')).toHaveText(LINE)
})

test('a backend without the dashboard is explained, and nothing looks like a real zero', async ({ page }) => {
  await page.route(`${BACKEND}/portfolio/**`, (route) => route.request().method() === 'OPTIONS' ? route.fallback() : route.fulfill({ status: 404, json: { code: 'NOT_FOUND', message: 'Not Found' }, headers: { 'Access-Control-Allow-Origin': '*' } }))
  await signIn(page, 'mira@worktrack.test')
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('The figures could not be loaded')
  await expect(page.getByRole('alert').first()).toContainText('Restart the backend')
  await expect(kpi(page, 'Running projects')).toContainText('–')
  await expect(page.locator('.kpis')).not.toContainText('0')
  await page.unroute(`${BACKEND}/portfolio/**`)
  await page.getByRole('button', { name: 'Try again' }).first().click()
  await expect(kpi(page, 'Running projects').locator('.sr-only')).toHaveText('1')
})
