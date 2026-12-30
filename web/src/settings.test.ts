import { describe, expect, it } from "vitest";
import { address, defaults, parse, type Settings } from "./settings";

const at = (path: string) => parse(new URL(path, "http://x"));

describe("the address", () => {
  it("is short when nothing was changed", () => {
    expect(address(defaults)).toBe("/");
    expect(at("/")).toEqual({ ...defaults, asOf: undefined, open: undefined });
  });
  it("brings every setting back", () => {
    const s: Settings = { page: "alerts", year: "labs-missing", asOf: "2026-08-03", rule: "period-band", deviations: 3, falseAlarms: 0.5, recentWeeks: 0, weeksPerDot: 4, perWeek: 40, open: undefined };
    expect(at(address(s))).toEqual(s);
  });
  it("can point to a dot, on the charts only", () => {
    const open = { metric: "alert_rate", index: 7 } as const;
    expect(address({ ...defaults, open })).toBe("/?dot=alert_rate-7");
    expect(at("/?dot=alert_rate-7").open).toEqual(open);
    expect(address({ ...defaults, page: "alerts", open })).toBe("/alerts");
    expect(at("/?dot=x-1").open).toBeUndefined();
  });
  it("does not mind a slash at the end", () => expect(at("/findings/").page).toBe("findings"));
  it("knows that February has no 30th", () => {
    expect(at("/?asOf=2026-02-30").asOf).toBeUndefined();
    expect(at("/?asOf=2026-02-28").asOf).toBe("2026-02-28");
  });
  it("ignores nonsense", () => {
    expect(at("/?rule=x&deviations=9&falseAlarms=NaN&recentWeeks=7&weeksPerDot=3&asOf=2026-13-45&year=../etc&perWeek=1e9")).toEqual({ ...defaults, asOf: undefined, open: undefined });
    expect(at("/nowhere").page).toBe("charts");
  });
});
