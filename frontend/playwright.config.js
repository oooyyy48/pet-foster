import { defineConfig, devices } from '@playwright/test'

const port = process.env.E2E_PORT || 4179
const baseURL = 'http://127.0.0.1:' + port

export default defineConfig({
  testDir: './tests/e2e',
  use: {
    ...devices['Desktop Chrome'],
    channel: process.env.PW_CHANNEL || undefined,
    baseURL,
    trace: 'retain-on-failure',
  },
  webServer: {
    command: 'node node_modules/vite/bin/vite.js --host 127.0.0.1 --port ' + port + ' --strictPort --bypass-lock',
    url: baseURL,
    env: { VITE_MAP_TILE_URL: 'https://tiles.test/{z}/{x}/{y}.png' },
  },
})
