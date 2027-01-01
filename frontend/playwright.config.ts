import { defineConfig } from '@playwright/test'
import { BACKEND, FRONTEND } from './e2e/addresses'

export default defineConfig({
  testDir: 'e2e',
  globalSetup: './e2e/backend.ts',
  workers: 1,
  reporter: 'list',
  use: { baseURL: FRONTEND },
  webServer: {
    command: 'npx vite build && npx vite preview --port 5174',
    url: FRONTEND,
    env: { VITE_API_URL: BACKEND },
    reuseExistingServer: false,
  },
})
