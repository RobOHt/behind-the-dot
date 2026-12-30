// Saves the API's answers for the first screens, so that they are there before the container is awake.
import { mkdirSync, rmSync, writeFileSync } from "node:fs";
import { question, recordedAt } from "./src/question.ts";

const api = process.env.API ?? "http://localhost:8080";
const out = new URL("../web/dist", import.meta.url).pathname;
const rules = ["rule=patient-count&falseAlarms=2&recentWeeks=8", "rule=period-band&deviations=2", "rule=standard-error-band&deviations=2"];
const years = ["steady", "second-hospital", "labs-missing", "fahrenheit"];

const questions = [
  "/api/cohorts",
  ...years.flatMap((y) => rules.map((r) => `/api/cohorts/${y}/dashboard?weeksPerDot=1&${r}`)),
  `/api/cohorts/steady/dashboard?weeksPerDot=1&${rules[0]}&asOf=2026-06-08`,
  ...rules.map((r) => `/api/alert-preview?weeksPerDot=1&patientsPerWeek=160&${r}`),
];

rmSync(`${out}/recorded`, { recursive: true, force: true });
mkdirSync(`${out}/recorded`, { recursive: true });
for (const q of questions) {
  const same = question(new URL(q, api));
  if (!same) throw new Error(`not a question: ${q}`);
  const r = await fetch(api + same);
  if (!r.ok) throw new Error(`${r.status} for ${same}`);
  writeFileSync(out + recordedAt(same), JSON.stringify(await r.json()));
}
console.log(`${questions.length} answers recorded`);
