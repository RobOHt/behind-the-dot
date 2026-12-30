// Takes the pictures in docs/uat from a running page.  node e2e/pictures.ts https://...
import { chromium, webkit, devices, type Page } from "@playwright/test";

const url = process.argv[2] ?? "http://localhost:4173";
const out = new URL("../../docs/uat/", import.meta.url).pathname;
const settle = async (page: Page) => { await page.waitForLoadState("networkidle"); await page.waitForTimeout(500); };

const chrome = await chromium.launch();
const page = await chrome.newPage({ viewport: { width: 1320, height: 1230 }, deviceScaleFactor: 1.5 });
const shot = async (name: string, path: string, act?: () => Promise<void>) => {
  await page.goto(url + path);
  await settle(page);
  await act?.();
  await settle(page);
  await page.screenshot({ path: `${out}${name}.png` });
};
const open = (chart: string, at: number) => async () => {
  const el = page.getByRole("application", { name: new RegExp(`^${chart}`) });
  const box = (await el.boundingBox())!;
  await el.click({ position: { x: box.width * at, y: box.height / 2 } });
  await page.getByRole("dialog").getByRole("button", { name: /^Caught/ }).first().click();
};
await shot("01-narrow-band", "/?rule=standard-error-band");
await shot("02-counted-from-patients", "/");
await shot("03-new-hospital", "/?year=second-hospital");
await shot("04-behind-a-dot", "/?year=second-hospital", open("Recall", 0.7));
await shot("05-monday-morning", "/?asOf=2026-06-08");
await shot("06-try-an-alert", "/alerts?rule=period-band&deviations=3");
await shot("07-findings", "/findings");
await chrome.close();

const safari = await webkit.launch();
const phone = await safari.newPage(devices["iPhone 15"]);
await phone.goto(`${url}/?year=labs-missing`);
await settle(phone);
await phone.getByRole("application", { name: /^Alert rate/ }).scrollIntoViewIfNeeded();
await phone.screenshot({ path: `${out}08-phone.png` });
await safari.close();
