import AxeBuilder from "@axe-core/playwright";
import { expect, test, type Page } from "@playwright/test";
import { addToCart, ADMIN, login, orderByTransfer } from "./shop";

const sizes = { desktop: { width: 1440, height: 900 }, phone: { width: 390, height: 844 } };

async function check(page: Page, name: string) {
  await page.waitForLoadState("networkidle");
  const overflow = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
  expect.soft(overflow, `${name} scrolls sideways`).toBeLessThanOrEqual(0);
  const { violations } = await new AxeBuilder({ page }).withTags(["wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa"]).analyze();
  expect.soft(violations.map((v) => `${v.id}: ${v.nodes.map((n) => n.target).join(" ")}`), name).toEqual([]);
  if (process.env.SHOTS) await page.screenshot({ path: `${process.env.SHOTS}/${name}.png`, fullPage: true });
}

for (const [size, viewport] of Object.entries(sizes)) {
  test.describe(size, () => {
    test.use({ viewport });

    test("shop pages are accessible and fit the screen", async ({ page }) => {
      for (const [name, path] of Object.entries({ home: "/", product: "/produkt/brazil-cerrado", "empty-cart": "/kosik", privacy: "/soukromi", missing: "/neexistuje" })) {
        await page.goto(path);
        await expect(page.getByRole("heading", { level: 1 })).toBeVisible();
        await check(page, `${size}-${name}`);
      }
      await addToCart(page, "ethiopia-yirgacheffe");
      await page.goto("/kosik");
      await check(page, `${size}-cart`);
      await page.goto("/pokladna");
      await page.getByRole("button", { name: "Objednat" }).click();
      await expect(page.getByText("Vyplňte jméno")).toBeVisible();
      await check(page, `${size}-checkout-errors`);
    });

    test("order and admin pages are accessible and fit the screen", async ({ page }) => {
      const number = await orderByTransfer(page, "ethiopia-yirgacheffe");
      await check(page, `${size}-order`);
      await page.goto("/admin/login");
      await check(page, `${size}-admin-login`);
      await login(page, ...ADMIN);
      await check(page, `${size}-admin-orders`);
      await page.goto(`/admin/orders/${number}`);
      await expect(page.getByRole("button", { name: "Mark as paid" })).toBeVisible();
      await check(page, `${size}-admin-order`);
      await page.goto("/admin/stock");
      await expect(page.getByRole("table")).toBeVisible();
      await check(page, `${size}-admin-stock`);
      await page.goto("/admin/outbox");
      await check(page, `${size}-admin-outbox`);
    });
  });
}
