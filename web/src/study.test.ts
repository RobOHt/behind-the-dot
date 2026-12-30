import { describe, expect, it } from "vitest";
import { count, delay, percent, run, study } from "./study";

// The sentences on the findings page only hold while these do. A new study that breaks one has to change the text.
describe("what the findings page says", () => {
  const mine = run("count-2-recent-8"), wide = run("period-3");
  it("most dots leave the narrow band", () => expect(run("whole-set-2").falseAlarms.any).toBeGreaterThan(104));
  it("three SD between weeks is about as good", () => {
    expect(Math.abs(wide.falseAlarms.any - mine.falseAlarms.any)).toBeLessThan(0.5);
    expect(Math.abs(wide.noticed.labs_missing.any.in4 - mine.noticed.labs_missing.any.in4)).toBeLessThan(0.05);
  });
  it("until the unit changes size", () => expect(run("period-3", 40, 160).falseAlarms.any).toBeGreaterThan(20 * run("count-2-recent-8", 40, 160).falseAlarms.any));
  it("recall is slow and the alert rate is fast", () => {
    expect(mine.noticed.second_hospital.recall.median).toBeGreaterThanOrEqual(6);
    expect(mine.noticed.second_hospital.alert_rate.median).toBe(1);
  });
  it("precision hardly changes at the second hospital", () => expect(study.levels.before.precision - study.levels.second_hospital.precision).toBeLessThan(0.03));
  it("few patients are open after two days, but many of the septic ones", () => {
    const d = delay(2, "leave_out");
    expect(d.septicOpen).toBeGreaterThan(5 * d.open);
    expect(d.finalPrecision - d.precision).toBeGreaterThan(0.04);
    expect(d.finalPrecision - delay(7, "leave_out").precision).toBeLessThan(0.01);
  });
  it("rounds in one way", () => {
    expect([count(145.76), count(1.44), percent(0.5638)]).toEqual(["146", "1.4", "56%"]);
  });
});
