import { expect, test, type Page } from '@playwright/test'
import { signIn } from './fixtures'
import { apiAs, projectWithWork } from './work'

test.beforeAll(({ playwright }) => playwright.request.newContext().then(projectWithWork))

const LINE = ['2Backlog', '1Ready', '2In progress', '1In review', '2Completed', '1Blocked']
const stations = (page: Page, name: string) => page.getByRole('list', { name }).getByRole('listitem')

test('Staff see where their own work stands', async ({ page }) => {
  await signIn(page, 'leo@worktrack.test')
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('1 item blocked, 1 overdue')
  await expect(stations(page, 'Your work items by status')).toHaveText(LINE)
  await expect(page.getByRole('region', { name: 'Blocked' }).getByRole('listitem')).toContainText(['Connect the payment provider'])
  await expect(page.getByRole('region', { name: 'Overdue' }).getByRole('listitem')).toContainText(['Speed up the first page'])
  await expect(page.getByRole('region', { name: 'Moving now' }).getByRole('listitem')).toHaveCount(2)
  // Leo cannot approve work, so none waits for Leo
  await expect(page.getByText('Nothing waits for a review.')).toBeVisible()
})

test('an Admin sees the department', async ({ page }) => {
  await signIn(page, 'mira@worktrack.test')
  await expect(page.getByText('Design, Bengaluru')).toBeVisible()
  await expect(stations(page, 'Work items of Design by status')).toHaveText(LINE)
  await page.getByRole('region', { name: 'Waiting for review' }).getByRole('link', { name: 'New empty state for search' }).click()
  await expect(page.getByRole('button', { name: 'Approve and complete' })).toBeVisible()
})

test('a Super-Admin sees the projects and every department', async ({ page, request }) => {
  const { projectsByStatus } = await (await apiAs(request, 'asha@worktrack.test'))('GET', '/dashboards/super-admin')
  await signIn(page, 'asha@worktrack.test')
  await expect(stations(page, 'Projects by status')).toHaveText([`${projectsByStatus.DRAFT ?? 0}Draft`, `${projectsByStatus.ACTIVE}Active`, `${projectsByStatus.COMPLETED ?? 0}Completed`])
  await expect(page.getByRole('row')).toHaveCount(5)
  await expect(page.getByRole('row', { name: /Design/ })).toHaveText('DesignBengaluru21111')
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
    await expect(page.getByRole('heading', { level: 1 })).toContainText('blocked')
    await fits()
    await page.getByRole('button', { name: 'Sign out' }).click()
    await expect(page).toHaveURL('/login')
  }
})

test('the project counts finished items, also without estimates', async ({ page }) => {
  await signIn(page, 'leo@worktrack.test')
  await page.getByRole('link', { name: 'Projects', exact: true }).click()
  await page.getByRole('link', { name: 'Customer app' }).click()
  await expect(page.getByText('2 of 9 work items')).toBeVisible()
  await expect(stations(page, 'Work items of this project by status')).toHaveText(LINE)
})
