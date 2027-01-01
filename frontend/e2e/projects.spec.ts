import { expect, test, type Page } from '@playwright/test'
import { signIn } from './fixtures'
import { apiAs } from './work'

const row = (page: Page, empId: string) => page.getByRole('region', { name: 'Members' }).getByRole('listitem').filter({ hasText: empId })
const dialog = (page: Page) => page.getByRole('dialog')
const button = (page: Page, name: string) => page.getByRole('button', { name, exact: true })

async function open(page: Page, email: string, path: string) {
  await page.goto('/login')
  await signIn(page, email)
  await expect(page.getByRole('button', { name: 'Sign out' })).toBeVisible()
  await page.goto(path)
}

test('an Admin creates, edits, starts and completes a project', async ({ page }) => {
  await open(page, 'kiran@worktrack.test', '/projects')
  await button(page, 'New project').click()
  await dialog(page).getByLabel('Name').fill('Website relaunch')
  await dialog(page).getByLabel('Key').fill('web')
  await dialog(page).getByLabel('Start date').fill('2026-12-01')
  await button(page, 'Create project').click()
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Website relaunch')
  await expect(page.getByText('WEB, Bengaluru')).toBeVisible()
  await expect(page.getByText('Draft', { exact: true })).toBeVisible()

  await button(page, 'Edit details').click()
  await dialog(page).getByLabel('Description').fill('New pages\nand <b>faster</b>')
  await button(page, 'Save').click()
  await expect(dialog(page)).toBeHidden()
  await expect(page.getByText('and <b>faster</b>')).toBeVisible()

  await button(page, 'Start project').click()
  await dialog(page).getByRole('button', { name: 'Start project' }).click()
  await expect(page.getByText('Active', { exact: true })).toBeVisible()

  await button(page, 'Complete project').click()
  await dialog(page).getByRole('button', { name: 'Keep as it is' }).click()
  await expect(page.getByText('Active', { exact: true })).toBeVisible()
  await button(page, 'Complete project').click()
  await dialog(page).getByRole('button', { name: 'Complete project' }).click()
  await expect(page.getByText('This project is closed and can only be read')).toBeVisible()
  await expect(button(page, 'Edit details')).toBeHidden()
  await page.getByRole('link', { name: 'Members' }).click()
  await expect(row(page, 'EM000002')).toBeVisible()
  await expect(button(page, 'Add a member')).toBeHidden()
})

test('a key that is already used is explained and the entries stay', async ({ page, request }) => {
  const admin = await apiAs(request, 'kiran@worktrack.test')
  await admin('POST', '/projects', { projectKey: 'TWICE', name: 'First', workspaceId: 1, deptId: 'D1' })
  await open(page, 'kiran@worktrack.test', '/projects')
  await button(page, 'New project').click()
  await dialog(page).getByLabel('Name').fill('Second')
  await dialog(page).getByLabel('Key').fill('TWICE')
  await button(page, 'Create project').click()
  await expect(dialog(page).getByRole('alert')).toContainText('already exists')
  await expect(dialog(page).getByLabel('Name')).toHaveValue('Second')
  await page.keyboard.press('Escape')
  await expect(dialog(page)).toBeHidden()
})

test('members are added, changed, made owner and removed', async ({ page, request }) => {
  const admin = await apiAs(request, 'kiran@worktrack.test')
  const { projectId } = await admin('POST', '/projects', { projectKey: 'TEAM', name: 'Team project', workspaceId: 1, deptId: 'D1' })
  await open(page, 'kiran@worktrack.test', `/projects/${projectId}/members`)

  await button(page, 'Add a member').click()
  await dialog(page).getByLabel('Employee id').fill('EM999999')
  await button(page, 'Add').click()
  await expect(dialog(page).getByRole('alert')).toBeVisible()
  await dialog(page).getByLabel('Employee id').fill('EM000004')
  await button(page, 'Add').click()
  await expect(row(page, 'EM000004')).toContainText('Contributor')

  await row(page, 'EM000002').getByRole('button', { name: 'Remove' }).click()
  await button(page, 'Remove').last().click()
  await expect(dialog(page).getByRole('alert')).toContainText('last active OWNER')
  await button(page, 'Cancel').click()

  await row(page, 'EM000004').getByRole('button', { name: 'Change role' }).click()
  await dialog(page).getByLabel('Role').selectOption('Viewer')
  await expect(dialog(page)).toContainText('open items become unassigned')
  await dialog(page).getByRole('button', { name: 'Change role' }).click()
  await expect(row(page, 'EM000004')).toContainText('Viewer')

  await row(page, 'EM000002').getByRole('button', { name: 'Transfer ownership' }).click()
  await dialog(page).getByLabel('New owner').selectOption('EM000004')
  await dialog(page).getByLabel('New role of EM000002').selectOption('Contributor')
  await button(page, 'Transfer').click()
  await expect(row(page, 'EM000004')).toContainText('Owner')
  await expect(row(page, 'EM000002')).toContainText('Contributor')

  await row(page, 'EM000002').getByRole('button', { name: 'Remove' }).click()
  await dialog(page).getByRole('button', { name: 'Remove' }).click()
  await expect(row(page, 'EM000002')).toHaveCount(0)
})

test('what a member may not do is not offered', async ({ page, request }) => {
  const admin = await apiAs(request, 'kiran@worktrack.test')
  const { projectId } = await admin('POST', '/projects', { projectKey: 'ROLES', name: 'Roles project', workspaceId: 1, deptId: 'D1' })
  const { id } = await admin('POST', `/projects/${projectId}/members`, { empId: 'EM000004', role: 'CONTRIBUTOR' })
  await open(page, 'ravi@worktrack.test', '/projects')
  await expect(button(page, 'New project')).toBeHidden()
  await page.getByRole('link', { name: 'Roles project' }).click()
  await expect(page.getByRole('heading', { name: 'About this project' })).toBeVisible()
  await expect(button(page, 'Edit details')).toBeHidden()
  await expect(button(page, 'Start project')).toBeHidden()
  await page.getByRole('link', { name: 'Members' }).click()
  await expect(row(page, 'EM000004')).toContainText('(you)')
  await expect(page.getByRole('region', { name: 'Members' }).getByRole('button')).toHaveCount(0)

  // A manager manages members, but not owners
  await admin('PUT', `/projects/${projectId}/members/${id}/role`, { role: 'MANAGER' })
  await page.reload()
  await expect(button(page, 'Add a member')).toBeVisible()
  await expect(row(page, 'EM000002').getByRole('button')).toHaveCount(0)
  await button(page, 'Add a member').click()
  await expect(dialog(page).getByLabel('Role').getByRole('option')).toHaveText(['Manager', 'Contributor', 'Viewer'])
})

test('a project of others is not shown', async ({ page, request }) => {
  const superAdmin = await apiAs(request, 'asha@worktrack.test')
  const { projectId } = await superAdmin('POST', '/projects', { projectKey: 'PUNE', name: 'Secret of Pune', workspaceId: 2, deptId: 'D1' })
  await open(page, 'ravi@worktrack.test', `/projects/${projectId}`)
  await expect(page.getByRole('heading', { name: 'This project cannot be shown' })).toBeVisible()
  await expect(page.getByText('Secret of Pune')).toHaveCount(0)
  await page.goto('/projects/abc')
  await expect(page.getByRole('heading', { name: 'Project not found' })).toBeVisible()
})

test('a Super-Admin opens the projects of a workspace', async ({ page }) => {
  await open(page, 'asha@worktrack.test', '/projects')
  await page.getByLabel('Show').selectOption('All of Pune')
  await expect(page.getByRole('link', { name: 'Secret of Pune' })).toBeVisible()
  await expect(page).toHaveURL(/view=workspace/)
  await page.reload()
  await expect(page.getByRole('link', { name: 'Secret of Pune' })).toBeVisible()
  await button(page, 'New project').click()
  await dialog(page).getByLabel('Workspace').selectOption('Bengaluru')
  await dialog(page).getByLabel('Department').selectOption('Operations')
  await dialog(page).getByLabel('Name').fill('Office move')
  await dialog(page).getByLabel('Key').fill('MOVE')
  await button(page, 'Create project').click()
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Office move')
})
