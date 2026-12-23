import { expect, type Page } from "@playwright/test";

/** Fails the test on anything the browser complains about, including a blocked Content-Security-Policy. */
export function watchConsole(page: Page) {
  const problems: string[] = [];
  page.on("console", (m) => m.type() === "error" && problems.push(m.text()));
  page.on("pageerror", (e) => problems.push(String(e)));
  return problems;
}

export async function addToCart(page: Page, slug: string) {
  await page.goto(`/produkt/${slug}`);
  await page.getByRole("button", { name: "Do košíku", exact: true }).click();
  await expect(page.getByRole("link", { name: "Košík 1 ks" })).toBeVisible();
}

export async function fillContact(page: Page) {
  await page.getByLabel("Jméno").fill("Jana");
  await page.getByLabel("Příjmení").fill("Nováková");
  await page.getByLabel("E-mail").fill("jana@example.cz");
  await page.getByLabel("Telefon").fill("+420 777 123 456");
}

/** Orders one product and returns the order number shown on the order page. */
export async function orderByTransfer(page: Page, slug: string) {
  await addToCart(page, slug);
  await page.goto("/pokladna");
  await fillContact(page);
  await page.getByRole("option").first().click();
  await page.getByRole("button", { name: "Objednat" }).click();
  await expect(page).toHaveURL(/\/objednavka\//);
  return orderNumber(page);
}

export async function orderNumber(page: Page) {
  const heading = await page.getByRole("heading", { name: /Objednávka \d{10}/ }).textContent();
  return heading!.match(/\d{10}/)![0];
}

export async function login(page: Page, email: string, password: string) {
  await page.goto("/admin/login");
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Password").fill(password);
  await page.getByRole("button", { name: "Log in" }).click();
  await expect(page.getByRole("heading", { name: "Orders" })).toBeVisible();
}

export const ADMIN = ["admin@kramek.example", process.env.ADMIN_PASSWORD ?? "change-me-now"] as const;
