import { defineConfig } from '@playwright/test';

/**
 * Browser tests run against a real backend and frontend.
 *
 * Start the stack first:
 *   backend : java -jar backend/target/insurance-management-backend-1.0.0.jar  (port 8080)
 *   frontend: cd frontend && npm run dev                                       (port 5173)
 *
 * Then run: cd e2e && npm test
 */
export default defineConfig({
  testDir: './tests',
  timeout: 180_000,
  expect: { timeout: 15_000 },
  fullyParallel: false,
  workers: 1,
  retries: 0,
  reporter: [['list']],
  use: {
    baseURL: process.env.E2E_BASE_URL || 'http://localhost:5173',
    // Tracing is disabled: Playwright's trace recorder fails with a protocol
    // error in some restricted sandboxes. Screenshots are taken explicitly.
    trace: 'off',
    screenshot: 'only-on-failure',
    video: 'off',
    viewport: { width: 1440, height: 900 },
  },
  projects: [
    {
      name: 'chromium',
      use: {
        browserName: 'chromium',
        viewport: { width: 1440, height: 900 },
        launchOptions: { args: ['--no-sandbox', '--disable-dev-shm-usage'] },
      },
    },
  ],
});
