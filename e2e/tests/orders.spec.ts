import { expect, test } from "@playwright/test";
import { addToCart, ADMIN, fillContact, login, orderByTransfer, orderNumber, watchConsole } from "./shop";

test("bank transfer order shows a QR Platba code and empties the cart", async ({ page }) => {
  const problems = watchConsole(page);
  await orderByTransfer(page, "ethiopia-yirgacheffe");
  const qr = page.getByRole("img", { name: "QR platba" });
  await expect(qr).toBeVisible();
  expect(await qr.evaluate((img: HTMLImageElement) => img.naturalWidth)).toBeGreaterThan(0);
  await expect(page.getByText("1265098001/5500")).toBeVisible();
  await expect(page.getByText("Z-BOX Praha 1, Testovací 1")).toBeVisible();
  await expect(page.getByRole("link", { name: "Košík 0 ks" })).toBeVisible();
  expect(problems).toEqual([]);
});

test("card order is paid through the gateway and packed in the admin", async ({ page, browser }) => {
  await addToCart(page, "konvicka-gooseneck");
  await page.goto("/pokladna");
  await fillContact(page);
  await page.getByLabel(/Doručení na adresu/).check();
  await page.getByLabel("Ulice a číslo domu").fill("Letenská 1");
  await page.getByLabel("Město").fill("Praha");
  await page.getByLabel("PSČ").fill("118 00");
  await page.getByLabel(/Kartou online/).check();
  await page.getByRole("button", { name: "Objednat" }).click();

  await expect(page.getByRole("heading", { name: "Falešná platební brána" })).toBeVisible();
  await expect(page.getByText("1 409 Kč")).toBeVisible();                   // 1 290 + 119 delivery
  await page.getByRole("button", { name: "Zaplatit" }).click();
  await expect(page.getByRole("heading", { name: "Zaplaceno, děkujeme!" })).toBeVisible({ timeout: 20_000 });
  const number = await orderNumber(page);

  const admin = await (await browser.newContext()).newPage();
  await login(admin, ...ADMIN);
  await admin.goto(`/admin/orders/${number}`);
  await admin.getByRole("button", { name: "Mark as packed" }).click();
  await expect(admin.getByText(`MOCK-${number}`)).toBeVisible();
  await expect(admin.getByText("GoPay said PAID").first()).toBeVisible();
});

test("leaving the gateway without paying keeps the order payable", async ({ page }) => {
  await addToCart(page, "ethiopia-yirgacheffe");
  await page.goto("/pokladna");
  await fillContact(page);
  await page.getByRole("option").first().click();
  await page.getByLabel(/Kartou online/).check();
  await page.getByRole("button", { name: "Objednat" }).click();
  await page.getByRole("button", { name: "Zpět bez placení" }).click();
  await expect(page.getByRole("heading", { name: "Čekáme na platbu" })).toBeVisible();
  await page.getByRole("button", { name: "Zaplatit kartou" }).click();
  await expect(page.getByRole("heading", { name: "Falešná platební brána" })).toBeVisible();
});

test("admin confirms a transfer; the read-only login sees no personal data", async ({ page, browser }) => {
  const number = await orderByTransfer(page, "ethiopia-yirgacheffe");

  const admin = await (await browser.newContext()).newPage();
  const problems = watchConsole(admin);
  await login(admin, ...ADMIN);
  await admin.getByLabel("Order number or email").fill(number);
  await admin.getByRole("link", { name: number }).click();
  await expect(admin.getByText("jana@example.cz")).toBeVisible();
  await admin.getByRole("button", { name: "Mark as paid" }).click();
  await expect(admin.getByRole("button", { name: "Mark as packed" })).toBeVisible();
  await expect(page.getByRole("heading", { name: "Zaplaceno, děkujeme!" })).toBeVisible();     // the customer's open page

  const demo = await (await browser.newContext()).newPage();
  await login(demo, "demo@kramek.example", "demo");
  await demo.goto(`/admin/orders/${number}`);
  await expect(demo.getByRole("heading", { name: number })).toBeVisible();
  await expect(demo.getByText("jana@example.cz")).toHaveCount(0);
  await expect(demo.getByText("Nováková")).toHaveCount(0);
  await expect(demo.getByRole("button", { name: /Mark as|Cancel/ })).toHaveCount(0);
  expect(problems.filter((p) => !p.includes("401"))).toEqual([]);                             // 401 = not logged in yet
});

test("asking for more than the stock explains the limit in Czech", async ({ page }) => {
  await addToCart(page, "rucni-mlynek");
  await page.goto("/kosik");
  const more = page.getByRole("button", { name: "Přidat kus" });
  for (let i = 0; i < 120 && !(await page.getByRole("alert").isVisible()); i++) {
    await expect(more).toBeEnabled();
    await more.click();
    await page.waitForLoadState("networkidle");
  }
  await expect(page.getByRole("alert")).toContainText("Víc kusů skladem nemáme");
  await page.reload();
  await expect(page.getByRole("heading", { name: "Košík", exact: true })).toBeVisible();      // it survived the reload
});
