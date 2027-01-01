import { expect, test } from '@playwright/test'
import { BACKEND } from './addresses'
import { NEW_PASSWORD, signIn, TEMPORARY_PASSWORD } from './fixtures'

test('a visitor is sent to sign in and then to the page they asked for', async ({ page }) => {
  await page.goto('/unknown?x=1')
  await expect(page).toHaveURL('/login')
  await signIn(page, 'kiran@worktrack.test')
  await expect(page).toHaveURL('/unknown?x=1')
  await expect(page.getByRole('heading', { name: 'Page not found' })).toBeVisible()
  await expect(page.getByText('Kiran Shah')).toBeVisible()
})

for (const [email, name, role, text] of [
  ['asha@worktrack.test', 'Asha Rao', 'Super-Admin', 'you oversee every workspace'],
  ['kiran@worktrack.test', 'Kiran Shah', 'Admin', 'Engineering'],
  ['ravi@worktrack.test', 'Ravi Iyer', 'Staff', 'Engineering'],
] as const) {
  test(`${role} sees their start page, also after a reload`, async ({ page }) => {
    await signIn(page, email)
    for (let i = 0; i < 2; i++) {
      await expect(page.getByRole('heading', { name: `Welcome, ${name}` })).toBeVisible()
      await expect(page.getByText(role, { exact: true })).toBeVisible()
      await expect(page.getByText(text)).toBeVisible()
      await page.reload()
    }
  })
}

test('a wrong password is explained and does not count as an ended session', async ({ page }) => {
  await signIn(page, 'kiran@worktrack.test', 'not-the-password')
  await expect(page.getByRole('alert')).toBeVisible()
  await expect(page.getByText('Your session has ended')).toBeHidden()
  await expect(page).toHaveURL('/login')
})

test('a temporary password must be changed before anything else', async ({ page }) => {
  await signIn(page, 'noor@worktrack.test')
  await expect(page.getByRole('heading', { name: 'Choose your own password' })).toBeVisible()
  await page.goto('/')
  await expect(page).toHaveURL('/change-password')
  await expect(page.getByRole('heading', { name: 'Choose your own password' })).toBeVisible()

  const submit = page.getByRole('button', { name: 'Change password' })
  await page.getByLabel('Current password').fill('wrong-current-password')
  await page.getByLabel('New password', { exact: true }).fill(NEW_PASSWORD)
  await page.getByLabel('Repeat new password').fill('something else')
  await expect(page.getByText('The two passwords are different')).toBeVisible()
  await expect(submit).toBeDisabled()
  await page.getByLabel('Repeat new password').fill(NEW_PASSWORD)
  await submit.click()
  await expect(page.getByRole('alert')).toBeVisible()
  await expect(page).toHaveURL('/change-password')

  await page.getByLabel('Current password').fill(TEMPORARY_PASSWORD)
  await submit.click()
  await expect(page.getByText('Your password is changed')).toBeVisible()
  await signIn(page, 'noor@worktrack.test', NEW_PASSWORD)
  await expect(page.getByRole('heading', { name: 'Welcome, Noor Khan' })).toBeVisible()
})

test('a token that the backend refuses ends the session', async ({ page }) => {
  await signIn(page, 'ravi@worktrack.test')
  await expect(page.getByRole('heading', { name: 'Welcome, Ravi Iyer' })).toBeVisible()
  await page.evaluate(() => sessionStorage.setItem('worktrack.token', 'not-a-token'))
  await page.reload()
  await expect(page.getByText('Your session has ended')).toBeVisible()
  expect(await page.evaluate(() => sessionStorage.length)).toBe(0)
})

test('the next person does not see the data of the one who signed out', async ({ page }) => {
  await signIn(page, 'kiran@worktrack.test')
  await expect(page.getByText('Kiran Shah').first()).toBeVisible()
  await page.getByRole('button', { name: 'Sign out' }).click()
  await expect(page).toHaveURL('/login')
  await signIn(page, 'asha@worktrack.test')
  await expect(page.getByRole('heading', { name: 'Welcome, Asha Rao' })).toBeVisible()
  await expect(page.getByText('Kiran')).toHaveCount(0)
})

test('an unreachable backend is explained and can be tried again', async ({ page }) => {
  await signIn(page, 'kiran@worktrack.test')
  await expect(page.getByRole('heading', { name: 'Welcome, Kiran Shah' })).toBeVisible()
  await page.route(`${BACKEND}/me`, (route) => route.abort())
  await page.reload()
  await expect(page.getByText('cannot be reached')).toBeVisible({ timeout: 15_000 })
  await page.unroute(`${BACKEND}/me`)
  await page.getByRole('button', { name: 'Try again' }).click()
  await expect(page.getByRole('heading', { name: 'Welcome, Kiran Shah' })).toBeVisible()
})
