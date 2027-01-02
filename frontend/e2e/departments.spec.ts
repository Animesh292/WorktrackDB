import { expect, test, type Page } from '@playwright/test'
import { open } from './fixtures'
import { apiAs, project } from './work'

const ASHA = 'asha@worktrack.test'
const dialog = (page: Page) => page.getByRole('dialog')
const entry = (page: Page, text: string | RegExp) => page.getByRole('list', { name: 'History' }).getByRole('listitem').filter({ hasText: text })

test('a Super-Admin sets up a department, gives it a head and makes it inactive', async ({ page, request }) => {
  await open(page, ASHA, '/')
  await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'Departments' }).click()
  await page.getByRole('button', { name: 'New department' }).click()
  await dialog(page).getByLabel('Workspace').selectOption('Bengaluru')
  await dialog(page).getByLabel('Name').fill('Quality')
  await expect(dialog(page).getByLabel('Code')).toHaveValue('QUAL')
  await dialog(page).getByLabel('Places').fill('20')
  await dialog(page).getByLabel('Code').fill('d1')
  await expect(dialog(page).getByText('D1 is already used in this workspace')).toBeVisible()
  await expect(dialog(page).getByRole('button', { name: 'Create department' })).toBeDisabled()
  await dialog(page).getByLabel('Code').fill('qa')
  await dialog(page).getByRole('button', { name: 'Create department' }).click()
  await expect(page).toHaveURL('/departments/1/QA')
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Quality')

  await page.getByRole('button', { name: 'Choose a head' }).click()
  await expect(dialog(page).getByRole('option', { name: /Ravi/ })).toHaveCount(0)
  await dialog(page).getByLabel('Head').selectOption('Kiran Shah (EM000002), Engineering')
  await dialog(page).getByRole('button', { name: 'Save head' }).click()
  await expect(page.getByRole('region', { name: 'Head' })).toContainText('Kiran Shah')
  await expect(page.getByText('No head yet')).toHaveCount(0)

  await page.getByRole('region', { name: 'Details' }).getByRole('button', { name: 'Edit' }).click()
  await dialog(page).getByLabel('Budget (optional)').fill('5000.50')
  await dialog(page).getByRole('button', { name: 'Save' }).click()
  await expect(page.getByRole('region', { name: 'Details' })).toContainText('5,000.5')

  const { projectId } = await (await apiAs(request, ASHA))('POST', '/projects', { projectKey: 'QAP', name: 'Quality project', workspaceId: 1, deptId: 'QA' })
  await page.reload()
  await expect(page.getByRole('list', { name: 'Projects' })).toContainText('Quality project')
  await page.getByRole('button', { name: 'Make inactive' }).click()
  await expect(dialog(page)).toContainText('1 project will rest')
  await dialog(page).getByRole('button', { name: 'Make inactive' }).click()
  await expect(page.getByText('Its projects rest and can only be read')).toBeVisible()
  await page.goto(`/projects/${projectId}`)
  await expect(page.getByText('The department or its workspace is inactive, so this project rests')).toBeVisible()

  // Rolled back from the audit log, where the way there is described
  await page.goto('/departments/1/QA')
  await page.getByRole('link', { name: 'Audit log' }).last().click()
  const off = entry(page, 'made department Quality inactive')
  await expect(off).toContainText('Asha Rao (EM000001)')
  await expect(off).toContainText(/\d{1,2} \w{3} \d{4}, \d{1,2}:\d\d:\d\d [ap]m IST/)
  await expect(off).toContainText(/IP (127\.0\.0\.1|::1) /)
  await off.getByRole('button', { name: 'Roll back' }).click()
  await expect(dialog(page)).toContainText('Status: Inactive back to Active')
  await dialog(page).getByRole('button', { name: 'Roll back' }).click()
  await expect(dialog(page)).toBeHidden()
  await expect(off).toContainText('Rolled back by Asha Rao')
  await expect(off.getByRole('button')).toHaveCount(0)
  await expect(entry(page, 'made department Quality active')).toContainText('Rollback')
  await page.goto('/departments/1/QA')
  await expect(page.getByRole('button', { name: 'Make inactive' })).toBeVisible()
  // Nobody can apply for it any more, so that the other tests see the departments they know
  await page.getByRole('button', { name: 'Make inactive' }).click()
  await dialog(page).getByRole('button', { name: 'Make inactive' }).click()
  await expect(page.getByText('Its projects rest and can only be read')).toBeVisible()
})

test('departments can be found by name, head and state', async ({ page }) => {
  await open(page, ASHA, '/departments')
  const pune = page.getByRole('region', { name: 'Pune' })
  await expect(pune).toBeVisible()
  await page.getByLabel('Search').fill('kiran')
  await expect(page.getByRole('link', { name: 'Engineering' })).toBeVisible()
  await expect(pune).toHaveCount(0)
  await page.getByLabel('Search').fill('pune')
  await expect(pune.getByRole('link', { name: 'Support' })).toBeVisible()
  await page.getByLabel('State').selectOption('Inactive')
  await expect(page.getByText('No department matches')).toBeVisible()
})

test('an Admin rolls back an edit, and is stopped when it was changed again', async ({ page, request }) => {
  const { admin, path } = await project(request, 'UNDO', 'Undo project')
  await admin('PUT', path, { name: 'First name' })
  await open(page, 'kiran@worktrack.test', `${path}/history`)
  const edit = entry(page, /Undo project to First name/)
  await edit.getByRole('button', { name: 'Roll back' }).click()
  await admin('PUT', path, { name: 'Second name' })
  await dialog(page).getByRole('button', { name: 'Roll back' }).click()
  await expect(dialog(page).getByRole('alert')).toContainText('changed again')
  await dialog(page).getByRole('button', { name: 'Not now' }).click()
  for (const text of [/First name to Second name/, /Undo project to First name/]) {
    await entry(page, text).getByRole('button', { name: 'Roll back' }).click()
    await dialog(page).getByRole('button', { name: 'Roll back' }).click()
    await expect(dialog(page)).toBeHidden()
  }
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Undo project')

  // Somebody without the right reads the same entries without a button and without addresses
  await open(page, 'ravi@worktrack.test', `${path}/history`)
  await expect(entry(page, /First name to Second name/)).toBeVisible()
  await expect(page.getByRole('button', { name: 'Roll back' })).toHaveCount(0)
  await expect(page.getByText(/\bIP\b/)).toHaveCount(0)
})

test('the time that is left counts down by itself, and the action locks at the end', async ({ page, request }) => {
  const { path } = await project(request, 'TICK', 'Countdown project')
  await page.clock.install()
  await open(page, 'kiran@worktrack.test', `${path}/history`)
  const created = entry(page, 'created project')
  await expect(created.getByText(/^23 h 59 min \d\d s left$/)).toBeVisible()
  const before = await created.locator('.countdown').textContent()
  await page.clock.runFor(2000)
  await expect(created.locator('.countdown')).not.toHaveText(before!)
  await page.clock.fastForward('24:00:00')
  await expect(created.getByText('Locked after 24 hours')).toBeVisible()
  await expect(created.getByRole('button')).toHaveCount(0)
})

test('only a Super-Admin finds the departments', async ({ page }) => {
  await open(page, 'kiran@worktrack.test', '/')
  await expect(page.getByRole('link', { name: 'Departments' })).toHaveCount(0)
  for (const path of ['/departments', '/departments/1/D1', '/workspaces/1']) {
    await page.goto(path)
    await expect(page.getByRole('alert')).toBeVisible()
    await expect(page.getByRole('button', { name: /New|Edit|Make/ })).toHaveCount(0)
  }
})
