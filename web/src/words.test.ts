import { describe as group, expect, it } from "vitest";
import { dot } from "./test/dots";
import { describe, period, ruleWords, show, wait } from "./words";

group("words", () => {
  it("says what a calm dot shows", () => {
    expect(describe("recall", dot(0))).toBe("Jan 5 to Jan 11, 57%, 8 of 14 patients with sepsis. Within 21% to 93%.");
  });
  it("says why a dot is an alarm, and both reasons if there are two", () => {
    const text = describe("recall", dot(3, { alarm: true, trendAlarm: true, recent: 0.4, recentLow: 0.45, recentHigh: 0.7 }));
    expect(text).toContain("Outside its limits of 21% to 93%.");
    expect(text).toContain("The last eight weeks together are at 40%, outside their limits of 45% to 70%.");
    expect(text).not.toContain("Within");
  });
  it("does not judge an open week", () => {
    expect(describe("precision", dot(1, { state: "waiting", open: 12 }))).toContain("Not judged yet. The outcome of 12 of 160 patients is still open.");
  });
  it("copes with a week without anybody to look at", () => {
    expect(describe("precision", dot(1, { size: 0, hits: 0, value: undefined }))).toContain("no flagged patients");
  });
  it("shows the AUC as a number and the rest as a share", () => {
    expect(show("auc", 0.8)).toBe("0.80");
    expect(show("recall", 0.625)).toBe("63%");
  });
  it("does not shift days by the time zone", () => {
    expect(period({ from: "2026-03-02", to: "2026-03-09" })).toBe("Mar 2 to Mar 8");
  });
  it("gives short waits in days and long ones in weeks", () => {
    expect([wait(9), wait(21), wait(63)]).toEqual(["9 days", "21 days", "9 weeks"]);
  });
  it("names each rule", () => {
    const base = { deviations: 1, falseAlarms: 1, recentWeeks: 0, weeksPerDot: 1 } as const;
    expect(ruleWords({ ...base, rule: "patient-count" })).toContain("1 false alarm a year");
    expect(ruleWords({ ...base, rule: "period-band" })).toBe("a fixed band of 1 standard deviation between validation weeks");
    expect(ruleWords({ ...base, rule: "period-band", weeksPerDot: 4 })).toContain("periods of 4 weeks");
    expect(ruleWords({ ...base, rule: "standard-error-band", deviations: 2 })).toBe("a fixed band of 2 standard errors of the validation value");
  });
});
