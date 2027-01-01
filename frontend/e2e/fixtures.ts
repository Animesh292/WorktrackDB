import { expect, type Page } from '@playwright/test'

export const TEMPORARY_PASSWORD = 'Temporary-password-1'
export const NEW_PASSWORD = 'Chosen-password-22'

export async function signIn(page: Page, email: string, password = TEMPORARY_PASSWORD) {
  if (!page.url().endsWith('/login')) await page.goto('/login')
  await page.getByLabel('Work email').fill(email)
  await page.getByLabel('Password').fill(password)
  await page.getByRole('button', { name: 'Sign in' }).click()
}

export async function open(page: Page, email: string, path: string) {
  await page.goto('/login')
  await page.evaluate(() => sessionStorage.clear())
  await page.goto('/login')
  await signIn(page, email)
  await expect(page.getByRole('button', { name: 'Sign out' })).toBeVisible()
  await page.goto(path)
}
