// Clicks through the running shop and records the README's showcase as an MP4 and a GIF.
//   node record-showcase.mjs <output folder>      needs the shop on localhost:5173 and ffmpeg
import { chromium } from "@playwright/test";
import { execFile } from "node:child_process";
import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join, resolve } from "node:path";
import { promisify } from "node:util";

const run = promisify(execFile);
const out = resolve(process.argv[2] ?? "recording");
const work = mkdtempSync(join(tmpdir(), "showcase-"));
mkdirSync(out, { recursive: true });

const SHOP = process.env.BASE_URL ?? "http://localhost:5173";
const MAILPIT = process.env.MAILPIT_URL ?? "http://localhost:8025";
const SCALE = 1.5;                       // sharp text: a 1280×720 page becomes 1920×1080 pixels
const DESKTOP = { width: 1280, height: 720 };
const PHONE = { width: 390, height: 720 };
const STRIP = 64;                        // height of the caption strip under the page

const browser = await chromium.launch();
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const scenes = [];

/** Draws a mouse pointer that follows the real one, because recordings don't contain it. */
function drawPointer() {
  const add = () => {
    const ns = "http://www.w3.org/2000/svg";
    const svg = document.createElementNS(ns, "svg");
    const path = document.createElementNS(ns, "path");
    path.setAttribute("d", "M2 2 L2 20 L7 15.5 L10.2 22.5 L13.4 21 L10.3 14.2 L17 14 Z");
    path.setAttribute("fill", "#1a1a1a");
    path.setAttribute("stroke", "#fff");
    path.setAttribute("stroke-width", "1.6");
    svg.append(path);
    svg.setAttribute("aria-hidden", "true");
    Object.assign(svg.style, { position: "fixed", left: "-2px", top: "-2px", width: "26px", height: "26px", zIndex: 2147483647, pointerEvents: "none", opacity: 0 });
    document.documentElement.append(svg);
    addEventListener("mousemove", (e) => {
      svg.style.opacity = 1;
      svg.style.transform = `translate(${e.clientX}px, ${e.clientY}px)`;
    }, true);
    addEventListener("mousedown", (e) => {
      const ring = document.createElement("div");
      Object.assign(ring.style, { position: "fixed", left: `${e.clientX - 20}px`, top: `${e.clientY - 20}px`, width: "40px", height: "40px", borderRadius: "50%", background: "rgba(139,94,60,.45)", zIndex: 2147483646, pointerEvents: "none" });
      document.documentElement.append(ring);
      ring.animate([{ transform: "scale(.3)", opacity: 1 }, { transform: "scale(1.2)", opacity: 0 }], { duration: 450, easing: "ease-out" }).onfinish = () => ring.remove();
    }, true);
  };
  if (document.readyState === "loading") addEventListener("DOMContentLoaded", add);
  else add();
}

async function newPage(viewport, pointer = true) {
  const context = await browser.newContext({ baseURL: SHOP, viewport, deviceScaleFactor: SCALE });
  if (pointer) await context.addInitScript(drawPointer);
  const page = await context.newPage();
  page.at = { x: viewport.width * 0.62, y: viewport.height * 0.6 };
  if (pointer) page.on("domcontentloaded", () => page.mouse.move(page.at.x, page.at.y).catch(() => {}));
  return page;
}

/** Records one uninterrupted scene. `say` changes the caption from that moment on. */
async function scene(page, act) {
  const id = scenes.length;
  const dir = join(work, `scene${id}`);
  mkdirSync(dir);
  const frames = [];
  const captions = [];
  const cdp = await page.context().newCDPSession(page);
  cdp.on("Page.screencastFrame", ({ data, metadata, sessionId }) => {
    const file = join(dir, `${String(frames.length).padStart(5, "0")}.jpg`);
    writeFileSync(file, Buffer.from(data, "base64"));
    frames.push({ file, t: metadata.timestamp });
    cdp.send("Page.screencastFrameAck", { sessionId }).catch(() => {});
  });
  const size = page.viewportSize();
  await cdp.send("Page.startScreencast", { format: "jpeg", quality: 95, maxWidth: size.width * SCALE, maxHeight: size.height * SCALE });
  await page.mouse.move(page.at.x, page.at.y);
  await sleep(150);
  await act((text) => captions.push({ text, t: Date.now() / 1000 }));
  const end = Date.now() / 1000;
  await cdp.send("Page.stopScreencast");
  await cdp.detach();
  scenes.push({ id, dir, frames, captions, end });
}

/** Scrolls smoothly until the element sits comfortably inside the window. */
async function reveal(page, target) {
  await target.waitFor();
  const moved = await target.evaluate(async (el) => {
    const box = el.getBoundingClientRect();
    if (box.top >= 70 && box.bottom <= innerHeight - 50) return false;
    const from = scrollY;
    const max = document.documentElement.scrollHeight - innerHeight;
    const to = Math.max(0, Math.min(max, from + box.top + box.height / 2 - innerHeight * 0.5));
    const ms = Math.min(1100, 450 + Math.abs(to - from) * 0.7);
    const start = performance.now();
    await new Promise((done) => {
      const step = (now) => {
        const p = Math.min(1, (now - start) / ms);
        scrollTo({ top: from + (to - from) * (p < 0.5 ? 2 * p * p : 1 - (2 - 2 * p) ** 2 / 2), behavior: "instant" });
        if (p < 1) requestAnimationFrame(step);
        else done();
      };
      requestAnimationFrame(step);
    });
    return true;
  });
  if (moved) await sleep(200);
}

async function point(page, target) {
  await reveal(page, target);
  const box = await target.boundingBox();
  const to = { x: box.x + Math.min(box.width / 2, 160), y: box.y + box.height / 2 };
  const from = { ...page.at };
  const ms = Math.min(750, 260 + Math.hypot(to.x - from.x, to.y - from.y) * 0.7);
  const start = Date.now();
  for (let p = 0; p < 1; ) {
    p = Math.min(1, (Date.now() - start) / ms);
    const e = 1 - (1 - p) ** 3;
    await page.mouse.move(from.x + (to.x - from.x) * e, from.y + (to.y - from.y) * e);
    await sleep(12);
  }
  page.at = to;
}

async function click(page, target) {
  await point(page, target);
  await sleep(140);
  await page.mouse.down();
  await sleep(60);
  await page.mouse.up();
}

async function type(page, target, text) {
  await click(page, target);
  await page.keyboard.press("End");
  await page.keyboard.type(text, { delay: 32 });
}

const byButton = (page, name) => page.getByRole("button", { name, exact: true });

// ---------------------------------------------------------------- the shop, paid by card
const shop = await newPage(DESKTOP);
await shop.goto("/", { waitUntil: "networkidle" });
await scene(shop, async (say) => {
  say("Krámek, a demo Czech coffee e-shop");
  await sleep(2000);
  say("Coffee and gear, straight into the cart");
  await click(shop, shop.getByRole("button", { name: "Do košíku: Ruční mlýnek" }));
  await sleep(1300);
  await click(shop, shop.locator("#kava").getByRole("link", { name: "Vybrat balení" }).first());
  await shop.waitForURL(/\/produkt\//);
  say("Every size has its own price and live stock");
  await sleep(1100);
  await click(shop, shop.locator("label.opt").last());
  await sleep(1100);
  await click(shop, byButton(shop, "Do košíku"));
  await sleep(1300);
  await click(shop, shop.getByRole("link", { name: /^Košík/ }));
  await shop.waitForURL(/\/kosik/);
  say("The server prices the cart and checks the stock on every change");
  await sleep(1000);
  await click(shop, byButton(shop, "Přidat kus").first());
  await sleep(1400);
  await click(shop, shop.getByRole("link", { name: "K pokladně" }));
  await shop.waitForURL(/\/pokladna/);
  say("Checkout: contact, delivery and payment on one page");
  await sleep(700);
  await type(shop, shop.getByLabel("Jméno"), "Jana");
  await type(shop, shop.getByLabel("Příjmení"), "Nováková");
  await type(shop, shop.getByLabel("E-mail"), "jana@example.cz");
  await type(shop, shop.getByLabel("Telefon"), "777 123 456");
  await click(shop, shop.getByRole("option").nth(1));
  await sleep(700);
  await click(shop, shop.locator("label.choice", { hasText: "Kartou online" }));
  await sleep(900);
  await click(shop, byButton(shop, "Objednat"));
  await shop.getByRole("heading", { name: "Falešná platební brána" }).waitFor();
  say("Card payment, on a local stand-in for the GoPay gateway");
  await sleep(1500);
  await click(shop, byButton(shop, "Zaplatit"));
  await shop.getByRole("heading", { name: "Zaplaceno, děkujeme!" }).waitFor({ timeout: 20_000 });
  say("Paid only after the server has asked the gateway itself");
  await sleep(2600);
});

// ---------------------------------------------------------------- a second order, by transfer
// Placed off camera; the recording joins at the QR code.
const cardOrder = (await shop.getByRole("heading", { name: /Objednávka \d/ }).textContent()).match(/\d{10}/)[0];
await shop.goto("/produkt/konvicka-gooseneck");
await byButton(shop, "Do košíku").click();
await shop.getByRole("link", { name: "Košík 1 ks" }).waitFor();
await shop.goto("/pokladna");
await shop.getByLabel("Jméno").fill("Petr");
await shop.getByLabel("Příjmení").fill("Svoboda");
await shop.getByLabel("E-mail").fill("petr@example.cz");
await shop.getByLabel("Telefon").fill("+420 777 987 654");
await shop.getByRole("option").first().click();
await byButton(shop, "Objednat").click();
await shop.getByRole("img", { name: "QR platba" }).waitFor();
const transferOrder = (await shop.getByRole("heading", { name: /Objednávka \d/ }).textContent()).match(/\d{10}/)[0];
await shop.evaluate(() => scrollTo(0, 0));
await shop.waitForLoadState("networkidle");
await scene(shop, async (say) => {
  say("Bank transfer instead: scan the QR Platba code with a banking app");
  await sleep(700);
  await point(shop, shop.getByRole("img", { name: "QR platba" }));
  await sleep(2300);
});

const mail = await newPage(DESKTOP, false);
await mail.goto(`${MAILPIT}/view/latest.html?query=${encodeURIComponent(`subject:${transferOrder}`)}`);
await scene(mail, async (say) => {
  say("The confirmation email links back to the order and its QR code");
  await sleep(2800);
});

// ---------------------------------------------------------------- the admin
const admin = await newPage(DESKTOP);
await admin.goto("/admin/login", { waitUntil: "networkidle" });
await scene(admin, async (say) => {
  say("The admin is in English");
  await sleep(500);
  await type(admin, admin.getByLabel("Email"), "admin@kramek.example");
  await type(admin, admin.getByLabel("Password"), process.env.ADMIN_PASSWORD ?? "change-me-now");
  await click(admin, byButton(admin, "Log in"));
  await admin.getByRole("link", { name: transferOrder }).waitFor();
  say("Both orders are here: one paid by card, one waiting for the transfer");
  await sleep(2300);
  await click(admin, admin.getByRole("link", { name: transferOrder }));
  await byButton(admin, "Mark as paid").waitFor();
  say("Confirm the transfer, then pack the order");
  await sleep(1300);
  await click(admin, byButton(admin, "Mark as paid"));
  await byButton(admin, "Mark as packed").waitFor();
  await sleep(1100);
  await click(admin, byButton(admin, "Mark as packed"));
  await admin.getByText(`MOCK-${transferOrder}`).waitFor();
  say("Packing creates the Packeta parcel (a mock in this demo)");
  await sleep(2600);
  await click(admin, admin.getByRole("link", { name: "Stock" }));
  await admin.getByRole("heading", { name: "Stock" }).waitFor();
  say("Reserved stock belongs to unpaid orders, so nothing is sold twice");
  await sleep(2700);
});

// ---------------------------------------------------------------- the customer again, and a phone
await scene(shop, async (say) => {
  say("The customer's page follows along on its own");
  await shop.evaluate(() => scrollTo(0, 0));
  await sleep(2500);
});

const phone = await newPage(PHONE, false);
await phone.goto("/", { waitUntil: "networkidle" });
await scene(phone, async (say) => {
  say("The same shop on a phone");
  await sleep(1300);
  await reveal(phone, phone.locator("#kava li").first());
  await sleep(1200);
  await reveal(phone, phone.locator("#vybaveni li").first());
  await sleep(1700);
});

// ---------------------------------------------------------------- captions, in the shop's own font
const writer = await newPage({ width: DESKTOP.width, height: STRIP }, false);
await writer.goto("/", { waitUntil: "networkidle" });
await writer.evaluate(() => {
  const strip = document.createElement("div");
  strip.id = "strip";
  Object.assign(strip.style, { position: "fixed", inset: 0, zIndex: 2147483647, display: "grid", placeItems: "center", background: "#2b211a", color: "#fff", fontSize: "23px", fontWeight: 600 });
  document.body.append(strip);
});
for (const s of scenes) {
  for (const [i, c] of s.captions.entries()) {
    await writer.evaluate((text) => (document.getElementById("strip").textContent = text), c.text);
    c.file = join(s.dir, `caption${i}.png`);
    await writer.screenshot({ path: c.file });
  }
}
await browser.close();

// ---------------------------------------------------------------- putting it together
/** ffmpeg's list of pictures and how long each stays. The last one is repeated, or ffmpeg drops its time. */
function playlist(file, items, start, end) {
  const lines = items.map((it, i) => {
    const from = i === 0 ? start : it.t;
    const to = items[i + 1]?.t ?? end;
    return `file '${it.file.replaceAll("\\", "/")}'\nduration ${Math.max(0.001, to - from).toFixed(4)}`;
  });
  writeFileSync(file, `ffconcat version 1.0\n${lines.join("\n")}\nfile '${items.at(-1).file.replaceAll("\\", "/")}'\n`);
}
const [w, h, strip] = [DESKTOP.width * SCALE, DESKTOP.height * SCALE, STRIP * SCALE];
const ffmpeg = (...args) => run("ffmpeg", ["-v", "error", "-y", ...args], { maxBuffer: 1 << 26 });

await Promise.all(
  scenes.map(async (s) => {
    const start = s.captions[0].t;
    const inside = s.frames.filter((f, i) => (s.frames[i + 1]?.t ?? s.end) > start);
    playlist(join(s.dir, "frames.txt"), inside, start, s.end);
    playlist(join(s.dir, "captions.txt"), s.captions, start, s.end);
    s.video = join(work, `scene${s.id}.mp4`);
    await ffmpeg(
      "-f", "concat", "-safe", "0", "-i", join(s.dir, "frames.txt"),
      "-f", "concat", "-safe", "0", "-i", join(s.dir, "captions.txt"),
      "-filter_complex",
      `[0:v]fps=30,scale=${w}:${h}:force_original_aspect_ratio=decrease,pad=${w}:${h}:(ow-iw)/2:(oh-ih)/2:color=0xE4DACF,setsar=1[a];[1:v]fps=30,scale=${w}:${strip},setsar=1[b];[a][b]vstack=shortest=1,format=yuv420p[v]`,
      "-map", "[v]", "-t", (s.end - start).toFixed(3), "-c:v", "libx264", "-preset", "veryfast", "-crf", "12", s.video,
    );
  }),
);
writeFileSync(join(work, "all.txt"), scenes.map((s) => `file '${s.video.replaceAll("\\", "/")}'`).join("\n"));
const all = ["-f", "concat", "-safe", "0", "-i", join(work, "all.txt")];
await Promise.all([
  // Keep it under 5 MB: GitHub doesn't play bigger videos on its file page.
  ffmpeg(...all, "-c:v", "libx264", "-preset", "slower", "-tune", "animation", "-crf", "26", "-pix_fmt", "yuv420p", "-movflags", "+faststart", "-map_metadata", "-1", join(out, "showcase.mp4")),
  ffmpeg(...all, "-vf", "fps=10,scale=960:-1:flags=lanczos,split[a][b];[a]palettegen=max_colors=128:stats_mode=diff[p];[b][p]paletteuse=dither=none:diff_mode=rectangle", join(out, "showcase.gif")),
]);
rmSync(work, { recursive: true, force: true });
console.log(`card order ${cardOrder}, transfer order ${transferOrder}`);
console.log(scenes.map((s) => `scene ${s.id}: ${(s.end - s.captions[0].t).toFixed(1)} s, ${s.frames.length} frames`).join("\n"));
