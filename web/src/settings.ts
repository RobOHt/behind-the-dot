import { useCallback, useSyncExternalStore } from "react";
import type { RuleSettings } from "./api/client";

export type Page = "charts" | "alerts" | "findings";
export type Settings = RuleSettings & { page: Page; year: string; asOf?: string; perWeek: 40 | 80 | 160 };

export const defaults: Settings = {
  page: "charts", year: "steady", rule: "patient-count", deviations: 2, falseAlarms: 2, recentWeeks: 8, weeksPerDot: 1, perWeek: 160,
};
const paths: Record<Page, string> = { charts: "/", alerts: "/alerts", findings: "/findings" };

const pick = <T extends string | number>(raw: string | null, allowed: readonly T[], otherwise: T): T =>
  allowed.find((a) => String(a) === raw) ?? otherwise;

/** The address holds all settings, so a link shows somebody else exactly the same charts. Nonsense falls back. */
export function parse(url: URL): Settings {
  const q = url.searchParams;
  const page = (Object.keys(paths) as Page[]).find((p) => paths[p] === url.pathname) ?? "charts";
  const falseAlarms = Number(q.get("falseAlarms"));
  const asOf = q.get("asOf");
  const year = q.get("year");
  return {
    page,
    year: year && /^[a-z-]{1,40}$/.test(year) ? year : defaults.year,
    asOf: asOf && /^\d{4}-\d{2}-\d{2}$/.test(asOf) && !Number.isNaN(Date.parse(asOf)) ? asOf : undefined,
    rule: pick(q.get("rule"), ["patient-count", "period-band", "whole-set-band"], defaults.rule),
    deviations: pick(q.get("deviations"), [1, 2, 3], defaults.deviations),
    falseAlarms: falseAlarms >= 0.5 && falseAlarms <= 12 ? falseAlarms : defaults.falseAlarms,
    recentWeeks: pick(q.get("recentWeeks"), [0, 8], defaults.recentWeeks),
    weeksPerDot: pick(q.get("weeksPerDot"), [1, 2, 4], defaults.weeksPerDot),
    perWeek: pick(q.get("perWeek"), [40, 80, 160], defaults.perWeek),
  };
}

export function address(s: Settings): string {
  const q = new URLSearchParams();
  for (const [key, value] of Object.entries(s)) {
    if (key !== "page" && value !== undefined && value !== defaults[key as keyof Settings]) q.set(key, String(value));
  }
  const query = q.toString();
  return paths[s.page] + (query ? `?${query}` : "");
}

const listeners = new Set<() => void>();
const subscribe = (f: () => void) => {
  listeners.add(f);
  window.addEventListener("popstate", f);
  return () => {
    listeners.delete(f);
    window.removeEventListener("popstate", f);
  };
};

export function useSettings() {
  const href = useSyncExternalStore(subscribe, () => window.location.href);
  const settings = parse(new URL(href));
  const change = useCallback((next: Partial<Settings>) => {
    const now = parse(new URL(window.location.href));
    const to = address({ ...now, ...next });
    // A new page is a step you can go back from. Turning a knob is not.
    if (next.page && next.page !== now.page) {
      window.history.pushState(null, "", to);
      window.scrollTo(0, 0);
    } else window.history.replaceState(null, "", to);
    for (const f of listeners) f();
  }, []);
  return [settings, change] as const;
}
