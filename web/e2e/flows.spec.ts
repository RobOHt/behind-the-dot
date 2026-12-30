import AxeBuilder from "@axe-core/playwright";
import { expect, test, type Page } from "@playwright/test";

const alarms = async (page: Page) => Number(/(\d+) of \d+ judged/.exec((await page.getByTestId("summary").textContent()) ?? "")?.[1]);
const ready = (page: Page) => expect(page.getByTestId("summary")).toContainText("judged dots");

test.beforeEach(async ({ page }) => {
  page.on("pageerror", (e) => { throw e; });
});

test("a narrow band calls most of a quiet year an alarm", async ({ page }) => {
  await page.goto("/");
  await ready(page);
  expect(await alarms(page)).toBeLessThan(5);
  await page.getByRole("button", { name: "±2 SE of the validation value" }).click();
  await expect.poll(() => alarms(page)).toBeGreaterThan(100);
  await expect(page.getByTestId("alarms-recall")).toContainText(/\d+ alarms/);
  await expect(page).toHaveURL(/rule=standard-error-band/);
  await page.reload();
  await expect.poll(() => alarms(page)).toBeGreaterThan(100);
});

test("a dot opens the patients behind it", async ({ page }) => {
  await page.goto("/?year=labs-missing");
  await ready(page);
  const chart = page.getByRole("application", { name: /^Recall/ });
  await chart.scrollIntoViewIfNeeded();
  const box = (await chart.boundingBox())!;
  await chart.click({ position: { x: box.width * 0.5, y: box.height * 0.5 } });
  const drawer = page.getByRole("dialog");
  await expect(drawer.getByRole("heading", { name: /^Recall, / })).toBeVisible();
  const text = (await drawer.textContent())!;
  const [, hits, size] = /(\d+) of (\d+) patients with sepsis/.exec(text)!;
  await expect(drawer.getByRole("button", { name: /^Caught/ })).toHaveCount(Number(hits));
  await expect(drawer.getByRole("button", { name: /^(Caught|Missed)/ })).toHaveCount(Number(size));
  await drawer.getByRole("button", { name: /^Caught/ }).first().click();
  await expect(drawer.getByRole("img", { name: /Hourly scores.*First alert in hour \d+.*Sepsis began/ })).toBeVisible();
  await expect(page).toHaveURL(/dot=recall-\d+/);
  await page.reload();
  await expect(drawer.getByText(`${hits} of ${size} patients with sepsis`)).toBeVisible();
  await page.keyboard.press("Escape");
  await expect(drawer).toBeHidden();
  await expect(page).toHaveURL(/\?year=labs-missing$/);
});

test("back closes the patients and stays on the page", async ({ page }) => {
  await page.goto("/alerts");
  await page.getByRole("link", { name: "Charts" }).click();
  await ready(page);
  await page.getByRole("region", { name: "Recall" }).getByRole("button", { name: "Table" }).click();
  await page.getByRole("button", { name: "Jan 5 to Jan 11" }).click();
  await expect(page.getByRole("dialog")).toBeVisible();
  await page.goBack();
  await expect(page.getByRole("dialog")).toBeHidden();
  await expect(page.getByRole("heading", { level: 1 })).toContainText("How many patients");
});

test("nothing old is shown while new charts load", async ({ page }) => {
  await page.goto("/?rule=standard-error-band");
  await expect.poll(() => alarms(page)).toBeGreaterThan(100);
  let go = () => {};
  const held = new Promise<void>((r) => { go = r; });
  await page.route("**/second-hospital/dashboard**", async (r) => { await held; await r.continue(); });
  await page.getByRole("button", { name: "New hospital" }).click();
  await expect(page.getByTestId("summary")).toContainText("Loading the charts");
  await expect(page.getByTestId("summary")).not.toContainText("judged dots");
  const box = (await page.getByRole("application", { name: /^Recall/, includeHidden: true }).boundingBox())!;
  await page.mouse.click(box.x + box.width * 0.7, box.y + box.height * 0.5);
  await expect(page.getByRole("dialog")).toHaveCount(0);
  go();
  await ready(page);
});

test("charts go back in time and leave the newest week unjudged", async ({ page }) => {
  await page.goto("/?asOf=2026-06-15");
  await ready(page);
  await expect(page.getByText("As it looked on June 15, 2026")).toBeVisible();
  const recall = page.getByRole("region", { name: "Recall" });
  await expect(recall.locator("[data-mark=open]")).toHaveCount(1);
  await expect(recall.locator("[data-mark]")).toHaveCount(23);
  await page.getByRole("button", { name: "Week on" }).click();
  await expect(recall.locator("[data-mark]")).toHaveCount(24);
  await page.getByRole("button", { name: "Whole year" }).click();
  await expect(recall.locator("[data-mark]")).toHaveCount(52);
  await expect(page).not.toHaveURL(/asOf/);
});

test("a chart can be read as a table", async ({ page }) => {
  await page.goto("/");
  await ready(page);
  const card = page.getByRole("region", { name: "Precision", exact: true });
  await card.getByRole("button", { name: "Table" }).click();
  await expect(card.getByRole("row")).toHaveCount(53);
  await card.getByRole("button", { name: "Jan 5 to Jan 11" }).click();
  await expect(page.getByRole("dialog").getByRole("heading", { name: "Precision, Jan 5 to Jan 11" })).toBeVisible();
});

test("an alert can be tried and then used", async ({ page }) => {
  await page.goto("/alerts");
  const number = page.getByTestId("false-alarms");
  await expect(number).toHaveText(/^\d/);
  expect(Number(await number.textContent())).toBeLessThan(2.5);
  await page.getByRole("radio", { name: /error of the validation value/ }).click();
  await expect.poll(async () => Number(await number.textContent())).toBeGreaterThan(100);
  await page.getByRole("radio", { name: /between weeks/ }).click();
  await page.getByRole("button", { name: "3 SD" }).click();
  await page.getByRole("button", { name: "40", exact: true }).click();
  await expect.poll(async () => Number(await number.textContent())).toBeLessThan(5);
  await page.getByRole("button", { name: "Use this rule on the charts" }).click();
  await ready(page);
  await expect(page.getByTestId("summary")).toContainText("3 standard deviations between validation weeks");
});

test("a problem is said out loud", async ({ page }) => {
  await page.route("**/dashboard**", (r) => r.fulfill({ status: 503, contentType: "application/problem+json", body: '{"detail":"The database is away."}' }));
  await page.goto("/");
  await expect(page.getByRole("alert")).toContainText("The database is away.");
});

for (const path of ["/", "/?rule=standard-error-band&asOf=2026-09-14", "/alerts", "/findings"]) {
  test(`${path} is accessible and fits the screen`, async ({ page }) => {
    await page.goto(path);
    if (path.startsWith("/?") || path === "/") await ready(page);
    else await expect(page.getByRole("heading", { level: 1 })).toBeVisible();
    if (path === "/alerts") await expect(page.getByTestId("false-alarms")).toBeVisible();
    await page.waitForTimeout(400);
    const { violations } = await new AxeBuilder({ page }).analyze();
    expect(violations.map((v) => `${v.id}: ${v.nodes[0]?.html}`)).toEqual([]);
    expect(await page.evaluate(() => document.documentElement.scrollWidth - innerWidth)).toBeLessThanOrEqual(0);
  });
}
