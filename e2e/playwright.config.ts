import { defineConfig, devices } from "@playwright/test";

// Runs against the whole shop:  docker compose --profile shop up -d --build
export default defineConfig({
  testDir: "tests",
  fullyParallel: true,
  workers: 3,
  timeout: 45_000,
  forbidOnly: !!process.env.CI,
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? [["list"], ["html", { open: "never" }]] : "list",
  use: {
    baseURL: process.env.BASE_URL ?? "http://localhost:5173",
    trace: "retain-on-failure",
    screenshot: "only-on-failure",
  },
  projects: [{ name: "chromium", use: { ...devices["Desktop Chrome"] } }],
});
