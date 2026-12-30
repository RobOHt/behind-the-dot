import raw from "../../data/study.json";
import type { MetricName } from "./api/client";

export type Noticed = { median: number | null; in28: number; in91: number; in182: number };
type Scope = MetricName | "any";
export type Run = {
  rule: string; perWeek: number; validationPerWeek: number; weeksPerDot: number;
  falseAlarms: Record<Scope, number>; quietYears: number;
  noticed: Record<"second_hospital" | "labs_missing" | "fahrenheit", Record<Scope, Noticed>>;
};
export type Delay = {
  days: number; unfinished: "count_as_healthy" | "leave_out"; open: number; septicOpen: number;
  precision: number; recall: number; alertRate: number; finalPrecision: number; finalRecall: number; finalAlertRate: number;
};
export type Level = Record<MetricName | "patients" | "septic", number>;
export const study = raw as unknown as {
  years: number; runs: Run[]; delay: Delay[];
  levels: Record<"before" | "second_hospital" | "labs_missing" | "fahrenheit" | "before_later_onset" | "second_hospital_later_onset", Level>;
};

export function run(rule: string, perWeek = 160, validationPerWeek = perWeek, weeksPerDot = 1): Run {
  const found = study.runs.find((r) => r.rule === rule && r.perWeek === perWeek && r.validationPerWeek === validationPerWeek && r.weeksPerDot === weeksPerDot);
  if (!found) throw new Error(`The study has no run for ${rule}.`);
  return found;
}
export function delay(days: number, unfinished: Delay["unfinished"]): Delay {
  const found = study.delay.find((d) => d.days === days && d.unfinished === unfinished);
  if (!found) throw new Error(`The study has no delay of ${days} days.`);
  return found;
}
export const percent = (v: number) => `${Math.round(v * 100)}%`;
/** Whole numbers from ten on, one decimal below. */
export const count = (v: number) => (v >= 10 ? String(Math.round(v)) : v.toFixed(1));
