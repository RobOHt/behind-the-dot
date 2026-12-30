import { defineConfig, devices } from "@playwright/test";

/** Runs against a page that is already up. E2E_URL picks which, for example the public one. */
export default defineConfig({
  testDir: "e2e",
  fullyParallel: true,
  workers: 4,
  retries: process.env.CI ? 1 : 0,
  timeout: 45_000,
  expect: { timeout: 20_000 },
  use: { baseURL: process.env.E2E_URL ?? "http://localhost:4173", trace: "retain-on-failure" },
  projects: [
    { name: "chrome", use: { ...devices["Desktop Chrome"] } },
    { name: "safari", use: { ...devices["Desktop Safari"] } },
    { name: "phone", use: { ...devices["iPhone 15"] } },
  ],
});
