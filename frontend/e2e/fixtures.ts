import type { Page } from '@playwright/test'

export const TEMPORARY_PASSWORD = 'Temporary-password-1'
export const NEW_PASSWORD = 'Chosen-password-22'

export async function signIn(page: Page, email: string, password = TEMPORARY_PASSWORD) {
  if (!page.url().endsWith('/login')) await page.goto('/login')
  await page.getByLabel('Work email').fill(email)
  await page.getByLabel('Password').fill(password)
  await page.getByRole('button', { name: 'Sign in' }).click()
}
