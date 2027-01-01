import { defineConfig } from 'vitest/config'
import react from '@vitejs/plugin-react'

export default defineConfig({
  plugins: [react()],
  // The backend allows http://localhost:5173 by default, so another port would fail on CORS
  server: { port: 5173, strictPort: true },
  preview: { port: 5173, strictPort: true },
  test: { include: ['src/**/*.test.ts'] },
})
