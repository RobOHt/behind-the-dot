import assert from "node:assert/strict";
import { test } from "node:test";
import { question, recordedAt } from "./src/question.ts";

const q = (path: string) => question(new URL(path, "https://x"));

test("the order of the parts does not matter", () => {
  assert.equal(q("/api/alert-preview?rule=period-band&deviations=2"), q("/api/alert-preview?deviations=2&rule=period-band&junk=1"));
});
test("different questions have different recordings", () => {
  const all = ["/api/cohorts", "/api/cohorts/steady/dashboard", "/api/cohorts/steady/dashboard?asOf=2026-06-15", "/api/cohorts/steady/dashboard?falseAlarms=2.5", "/api/cohorts/steady/dashboard?falseAlarms=25"].map((p) => recordedAt(q(p)!));
  assert.equal(new Set(all).size, all.length);
});
test("everything else is turned away", () => {
  for (const p of ["/api/", "/api/cohorts/", "/api/cohorts/STEADY/dashboard", "/actuator", "/api/stays/1/scores/x", "/api/cohorts/a%2Fb/dashboard"]) assert.equal(q(p), null, p);
});
test("a value cannot break out of its place", () => {
  assert.equal(q("/api/alert-preview?rule=a%26asOf%3Db"), "/api/alert-preview?rule=a%26asOf%3Db");
});
