import { expect, test } from '@playwright/test'
import { BACKEND } from './addresses'
import { signIn, TEMPORARY_PASSWORD } from './fixtures'

test('from registration over approval to the first sign-in', async ({ page, request }) => {
  await page.goto('/login')
  await page.getByRole('link', { name: 'Register as an employee' }).click()
  await page.getByLabel('First name').fill('Meera')
  await page.getByLabel('Last name').fill('Nair')
  await page.getByLabel('Work email').fill('meera@worktrack.test')
  await page.getByLabel('Phone number').fill('9000000001')
  await page.getByLabel('Gender').selectOption('Female')
  await page.getByLabel('Date of birth').fill('1998-04-12')
  await expect(page.getByLabel('Department')).toBeDisabled()
  await page.getByLabel('Workspace').selectOption('Pune')
  await expect(page.getByLabel('Department').getByRole('option')).toHaveText(['Choose a department', 'Support'])
  await page.getByLabel('Workspace').selectOption('Bengaluru')
  await page.getByLabel('Department').selectOption('Engineering')
  await page.getByRole('button', { name: 'Send registration' }).click()

  const id = (await page.getByTestId('registration-id').textContent())!
  await page.getByRole('link', { name: 'Check the status' }).click()
  await expect(page.getByText('Pending.')).toBeVisible()

  const login = await request.post(`${BACKEND}/login`, { data: { work_email: 'asha@worktrack.test', password: TEMPORARY_PASSWORD } })
  const { token } = await login.json()
  const approval = await request.post(`${BACKEND}/admin/approve/${id}`, {
    headers: { Authorization: `Bearer ${token}` },
    data: { role: 'Staff', departmentId: 'D1', workspaceId: 1 },
  })
  expect(approval.status(), await approval.text()).toBeLessThan(300)
  const password = Object.entries(await approval.json()).find(([key]) => /password/i.test(key))?.[1] as string

  await page.getByRole('button', { name: 'Check' }).click()
  await expect(page.getByText('Approved.')).toBeVisible()
  await signIn(page, 'meera@worktrack.test', password)
  await expect(page.getByRole('heading', { name: 'Choose your own password' })).toBeVisible()
})

test('the backend\'s field errors appear beside the fields', async ({ page }) => {
  await page.goto('/register')
  await page.getByLabel('First name').fill('   ')
  await page.getByLabel('Last name').fill('Nair')
  await page.getByLabel('Work email').fill('blank@worktrack.test')
  await page.getByLabel('Phone number').fill('9000000002')
  await page.getByLabel('Gender').selectOption('Other')
  await page.getByLabel('Date of birth').fill('1998-04-12')
  await page.getByLabel('Workspace').selectOption('Bengaluru')
  await page.getByLabel('Department').selectOption('Operations')
  await page.getByRole('button', { name: 'Send registration' }).click()
  await expect(page.getByLabel('First name')).toHaveAttribute('aria-invalid', 'true')
})

test('an unknown registration number is explained', async ({ page }) => {
  await page.goto('/registration')
  await page.getByLabel('Registration number').fill('11111111-1111-1111-1111-111111111111')
  await page.getByRole('button', { name: 'Check' }).click()
  await expect(page.getByRole('alert')).toBeVisible()
})
