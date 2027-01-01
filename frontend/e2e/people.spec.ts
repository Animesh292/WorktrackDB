import { expect, test, type APIRequestContext, type Page } from '@playwright/test'
import { BACKEND } from './addresses'
import { NEW_PASSWORD, open, signIn } from './fixtures'
import { apiAs } from './work'

const ASHA = 'asha@worktrack.test'
const KIRAN = 'kiran@worktrack.test'
const RAVI = 'ravi@worktrack.test'
const dialog = (page: Page) => page.getByRole('dialog')
const button = (page: Page, name: string) => page.getByRole('button', { name, exact: true })
const person = (page: Page, text: string) => page.getByRole('main').getByRole('listitem').filter({ hasText: text })

async function apply(request: APIRequestContext, firstName: string, departmentId = 'D1') {
  const response = await request.post(`${BACKEND}/register`, {
    data: { firstName, lastName: 'Test', workEmail: `${firstName.toLowerCase()}@worktrack.test`, phoneNumber: '9000000010', gender: 'Other', birthDate: '1995-01-01', workspaceId: 1, departmentId, experience: 2 },
  })
  expect(response.ok(), await response.text()).toBe(true)
}

/** A new employee, so that the other tests keep their people. */
async function hire(request: APIRequestContext, firstName: string, role = 'Staff') {
  await apply(request, firstName)
  const asha = await apiAs(request, ASHA)
  const { content } = await asha('GET', '/admin/registrations?status=Pending&size=100')
  const { registrationUUID } = content.find((a: { firstName: string }) => a.firstName === firstName)
  return (await asha('POST', `/admin/approve/${registrationUUID}`, { role, departmentId: 'D1', workspaceId: 1 })) as { empId: string; password: string }
}

test('an Admin approves an application and the password is shown once', async ({ page, request }) => {
  await apply(request, 'Tara')
  await apply(request, 'Omar', 'D2')
  await open(page, KIRAN, '/')
  await page.getByRole('link', { name: 'People', exact: true }).click()
  await expect(person(page, 'Tara Test')).toContainText('Engineering, Bengaluru')
  await expect(person(page, 'Omar Test')).toHaveCount(0)
  await person(page, 'Tara Test').getByRole('button', { name: 'Approve' }).click()
  await expect(dialog(page).getByLabel('Role').getByRole('option')).toHaveText(['Staff'])
  await dialog(page).getByRole('button', { name: 'Approve' }).click()
  const password = (await page.getByTestId('temporary-password').textContent())!
  expect(password.length).toBeGreaterThan(7)
  await page.keyboard.press('Escape')
  await page.keyboard.press('Escape')
  await expect(page.getByTestId('temporary-password')).toBeVisible()
  await button(page, 'I have noted the password').click()
  await expect(person(page, 'Tara Test')).toHaveCount(0)
  await expect(page.getByText(password)).toHaveCount(0)
  await page.getByLabel('Status').selectOption('Approved')
  await expect(person(page, 'Tara Test')).toBeVisible()
  await button(page, 'Sign out').click()
  await expect(page).toHaveURL('/login')
  await signIn(page, 'tara@worktrack.test', password)
  await expect(page.getByRole('heading', { name: 'Choose your own password' })).toBeVisible()
})

test('a Super-Admin sees why a department without a head cannot take people, and rejects', async ({ page, request }) => {
  await apply(request, 'Lena', 'D2')
  await open(page, ASHA, '/people')
  await person(page, 'Lena Test').getByRole('button', { name: 'Approve' }).click()
  await expect(dialog(page).getByLabel('Role').getByRole('option')).toHaveText(['Staff', 'Admin', 'Super-Admin'])
  await dialog(page).getByRole('button', { name: 'Approve' }).click()
  await expect(dialog(page).getByRole('alert')).toContainText('unoperational')
  await button(page, 'Cancel').click()
  await page.getByRole('link', { name: 'Employees' }).click()
  await page.getByLabel('Department').selectOption('Operations, Bengaluru')
  await expect(page.getByText('cannot be approved without one')).toBeVisible()
  await page.getByRole('link', { name: 'Applications' }).click()
  await person(page, 'Lena Test').getByRole('button', { name: 'Reject' }).click()
  await button(page, 'Reject application').click()
  await expect(person(page, 'Lena Test')).toHaveCount(0)
})

test('an employee is suspended, activated, promoted and terminated', async ({ page, request }) => {
  const { empId } = await hire(request, 'Jonas')
  await open(page, KIRAN, '/people/employees')
  await expect(person(page, 'EM000002').getByRole('button')).toHaveCount(0)
  const act = async (action: string) => {
    await person(page, empId).getByRole('button', { name: action }).click()
    await dialog(page).getByRole('button', { name: action }).click()
    await expect(dialog(page)).toBeHidden()
  }
  await act('Suspend')
  await expect(person(page, empId)).toContainText('Suspended')
  await act('Activate')
  await expect(person(page, empId)).toContainText('Active')
  await act('Change role')
  await expect(person(page, empId)).toContainText('Admin')
  await expect(person(page, empId).getByRole('button')).toHaveCount(0)

  await open(page, ASHA, '/people/employees')
  await page.getByLabel('Department').selectOption('Engineering, Bengaluru')
  await act('Terminate')
  await expect(person(page, empId)).toHaveCount(0)
  await expect(person(page, 'EM000004')).toBeVisible()
})

test('an Admin resets a forgotten password, which is shown once', async ({ page, request }) => {
  const { empId } = await hire(request, 'Nils')
  await open(page, KIRAN, '/people/employees')
  await person(page, empId).getByRole('button', { name: 'Reset password' }).click()
  await expect(dialog(page)).toContainText(`Reset password: Nils Test (${empId})`)
  await dialog(page).getByRole('button', { name: 'Reset password' }).click()
  const password = (await page.getByTestId('temporary-password').textContent())!
  expect(password).toHaveLength(12)
  for (let i = 0; i < 3; i++) await page.keyboard.press('Escape')
  await expect(page.getByTestId('temporary-password')).toBeVisible()
  await button(page, 'I have noted the password').click()
  await expect(dialog(page)).toBeHidden()
  await expect(page.getByText(password)).toHaveCount(0)
  await button(page, 'Sign out').click()

  await expect(page.getByText('Forgot your password? Ask your administrator')).toBeVisible()
  await signIn(page, 'nils@worktrack.test', password)
  await page.getByLabel('Current password').fill(password)
  await page.getByLabel('New password', { exact: true }).fill(NEW_PASSWORD)
  await page.getByLabel('Repeat new password').fill(NEW_PASSWORD)
  await button(page, 'Change password').click()
  await expect(page.getByText('Your password is changed')).toBeVisible()
  await signIn(page, 'nils@worktrack.test', NEW_PASSWORD)
  await page.getByRole('link', { name: /Notifications/ }).click()
  await expect(page.getByRole('main').getByRole('listitem').filter({ hasText: 'Your password was reset' })).toContainText('Done by Kiran Shah (EM000002)')
})

test('a department gets a new head and keeps the old one when the choice is not allowed', async ({ page, request }) => {
  const { empId } = await hire(request, 'Vera', 'Admin')
  await open(page, ASHA, '/people/employees')
  await page.getByLabel('Department').selectOption('Engineering, Bengaluru')
  await expect(page.getByText('Department head: Kiran Shah')).toBeVisible()
  await button(page, 'Replace').click()
  await dialog(page).getByLabel('Employee id').fill('EM000004')
  await button(page, 'Appoint').click()
  await expect(dialog(page).getByRole('alert')).toBeVisible()
  await dialog(page).getByLabel('Employee id').fill(empId)
  await button(page, 'Appoint').click()
  await expect(page.getByText(`Department head: Vera Test`)).toBeVisible()
  await button(page, 'Remove').click()
  await button(page, 'Remove head').click()
  await expect(page.getByText('Department head: nobody')).toBeVisible()
  await button(page, 'Appoint').click()
  await dialog(page).getByLabel('Employee id').fill('EM000002')
  await dialog(page).getByRole('button', { name: 'Appoint' }).click()
  await expect(page.getByText('Department head: Kiran Shah')).toBeVisible()

  // An Admin of the same workspace can also lead another department
  await page.getByLabel('Department').selectOption('Operations, Bengaluru')
  await button(page, 'Appoint').click()
  await dialog(page).getByLabel('Employee id').fill('EM000002')
  await dialog(page).getByRole('button', { name: 'Appoint' }).click()
  await expect(page.getByText('Department head: Kiran Shah')).toBeVisible()
})

test('a Super-Admin manages by employee id, and the backend has the last word', async ({ page, request }) => {
  const { empId } = await hire(request, 'Sami', 'Super-Admin')
  await open(page, ASHA, '/people/employees')
  const choose = async (id: string, action: string) => {
    await button(page, 'Manage by employee id').click()
    await dialog(page).getByLabel('Employee id').fill(id)
    await dialog(page).getByLabel('Action').selectOption(action)
    await button(page, 'Continue').click()
    await dialog(page).getByRole('button', { name: action }).click()
  }
  await choose(empId, 'Suspend')
  await expect(dialog(page)).toBeHidden()
  await choose('EM000001', 'Terminate')
  await expect(dialog(page).getByRole('alert')).toBeVisible()
})

test('Staff find no way to manage people', async ({ page }) => {
  await open(page, RAVI, '/people')
  await expect(page.getByRole('heading', { name: 'Only administrators can open this page' })).toBeVisible()
  await expect(page.getByRole('link', { name: 'People' })).toHaveCount(0)
})
