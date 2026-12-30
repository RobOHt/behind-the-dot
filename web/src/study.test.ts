import { describe, expect, it } from "vitest";
import { count, delay, percent, run, study } from "./study";

// The sentences on the findings page only hold while these do. A new study that breaks one has to change the text.
describe("what the findings page says", () => {
  const mine = run("count-2-recent-8"), wide = run("period-3"), small = run("count-2-recent-8", 40);
  const seen = (r: typeof mine, change: "second_hospital" | "labs_missing") => r.noticed[change].any.in28;
  it("most dots leave the narrow band", () => expect(run("standard-error-2").falseAlarms.any).toBeGreaterThan(104));
  it("three SD between weeks is about as good", () => {
    expect(Math.abs(wide.falseAlarms.any - mine.falseAlarms.any)).toBeLessThan(0.5);
    expect(Math.abs(seen(wide, "labs_missing") - seen(mine, "labs_missing"))).toBeLessThan(0.05);
  });
  it("if somebody keeps measuring it", () => {
    expect(run("period-3", 40, 160).falseAlarms.any).toBeGreaterThan(20 * small.falseAlarms.any);
    expect(Math.abs(run("period-3", 40).falseAlarms.any - small.falseAlarms.any)).toBeLessThan(0.5);
  });
  it("a third of the years at 40 patients, more than nine in ten at 160", () => {
    for (const r of [small, run("period-3", 40)]) expect(Math.abs(seen(r, "second_hospital") - 1 / 3)).toBeLessThan(0.05);
    for (const r of [mine, wide]) expect(seen(r, "second_hospital")).toBeGreaterThan(0.9);
  });
  it("recall is slow and the alert rate is fast", () => {
    expect(mine.noticed.second_hospital.recall.median).toBeGreaterThanOrEqual(42);
    expect(mine.noticed.second_hospital.alert_rate.median).toBeLessThanOrEqual(9);
  });
  it("precision hardly changes at the second hospital", () => expect(study.levels.before.precision - study.levels.second_hospital.precision).toBeLessThan(0.03));
  it("recall falls without the early cases too", () => expect(study.levels.before_later_onset.recall - study.levels.second_hospital_later_onset.recall).toBeGreaterThan(0.1));
  it("few patients are open after two days, but many of the septic ones", () => {
    const d = delay(2, "leave_out");
    expect(d.septicOpen).toBeGreaterThan(5 * d.open);
    expect(d.finalPrecision - d.precision).toBeGreaterThan(0.04);
    expect(d.finalPrecision - delay(7, "leave_out").precision).toBeLessThan(0.01);
    expect(d.finalAlertRate - d.alertRate).toBeLessThan(0.005);
  });
  it("rounds in one way", () => {
    expect([count(145.76), count(1.44), percent(0.5638)]).toEqual(["146", "1.4", "56%"]);
  });
});
