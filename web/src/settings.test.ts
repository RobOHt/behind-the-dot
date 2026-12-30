import { describe, expect, it } from "vitest";
import { address, defaults, parse, type Settings } from "./settings";

const at = (path: string) => parse(new URL(path, "http://x"));

describe("the address", () => {
  it("is short when nothing was changed", () => {
    expect(address(defaults)).toBe("/");
    expect(at("/")).toEqual({ ...defaults, asOf: undefined });
  });
  it("brings every setting back", () => {
    const s: Settings = { page: "alerts", year: "labs-missing", asOf: "2026-08-03", rule: "period-band", deviations: 3, falseAlarms: 0.5, recentWeeks: 0, weeksPerDot: 4, perWeek: 40 };
    expect(at(address(s))).toEqual(s);
  });
  it("ignores nonsense", () => {
    expect(at("/?rule=x&deviations=9&falseAlarms=NaN&recentWeeks=7&weeksPerDot=3&asOf=2026-13-45&year=../etc&perWeek=1e9")).toEqual({ ...defaults, asOf: undefined });
    expect(at("/nowhere").page).toBe("charts");
  });
});
