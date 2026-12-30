import type { Dot, MetricName, RuleSettings, StayGroup } from "./api/client";

export const metricWords: Record<MetricName, { name: string; about: string; who: string; low: number; high: number }> = {
  precision: { name: "Precision", about: "Of the patients the model flagged, how many went on to have sepsis.", who: "flagged patients", low: 0, high: 1 },
  recall: { name: "Recall", about: "Of the patients who had sepsis, how many were flagged before it began.", who: "patients with sepsis", low: 0, high: 1 },
  auc: { name: "AUC", about: "How often a patient with sepsis was scored higher than one without.", who: "patients with sepsis", low: 0.4, high: 1 },
  alert_rate: { name: "Alert rate", about: "How many of all patients were flagged.", who: "patients", low: 0, high: 0.8 },
};

export const groupWords: Record<StayGroup, { name: string; about: string }> = {
  caught: { name: "Caught", about: "had sepsis and was flagged before it began" },
  missed: { name: "Missed", about: "had sepsis and was not flagged in time" },
  false_alarm: { name: "False alarm", about: "was flagged and had no sepsis" },
  quiet: { name: "Quiet", about: "no alert, no sepsis" },
  open: { name: "Still open", about: "outcome not known yet" },
};

/** Which patients a chart is about. */
export const relevant: Record<MetricName, StayGroup[]> = {
  precision: ["caught", "false_alarm"],
  recall: ["caught", "missed"],
  auc: ["caught", "missed", "false_alarm", "quiet"],
  alert_rate: ["caught", "missed", "false_alarm", "quiet", "open"],
};

const short = new Intl.DateTimeFormat("en-CA", { month: "short", day: "numeric", timeZone: "UTC" });
const long = new Intl.DateTimeFormat("en-CA", { month: "long", day: "numeric", year: "numeric", timeZone: "UTC" });
const at = (day: string) => new Date(`${day}T00:00:00Z`);
export const shortDay = (day: string) => short.format(at(day));
export const longDay = (day: string) => long.format(at(day));
export const addDays = (day: string, n: number) => new Date(at(day).getTime() + n * 86_400_000).toISOString().slice(0, 10);
export const daysBetween = (a: string, b: string) => Math.round((at(b).getTime() - at(a).getTime()) / 86_400_000);

export function show(metric: MetricName, value: number | undefined): string {
  if (value === undefined) return "none";
  return metric === "auc" ? value.toFixed(2) : `${Math.round(value * 100)}%`;
}

export const period = (dot: Pick<Dot, "from" | "to">) => `${shortDay(dot.from)} to ${shortDay(addDays(dot.to, -1))}`;

/** Short waits in days, long ones in weeks. */
export const wait = (days: number) => (days <= 21 ? `${days} days` : `${Math.round(days / 7)} weeks`);

export const isAlarm = (dot: Dot) => dot.alarm || dot.trendAlarm;

/** One sentence that says everything the dot shows. It is the tooltip and also what a screen reader hears. */
export function describe(metric: MetricName, dot: Dot): string {
  const { who } = metricWords[metric];
  const parts: string[] = [];
  if (dot.value === undefined) parts.push(`${period(dot)}, no ${who}.`);
  else if (dot.hits === undefined) parts.push(`${period(dot)}, ${show(metric, dot.value)} with ${dot.size} ${who}.`);
  else parts.push(`${period(dot)}, ${show(metric, dot.value)}, ${dot.hits} of ${dot.size} ${who}.`);
  if (dot.state === "judged") {
    if (dot.alarm) parts.push(`Outside its limits of ${show(metric, dot.low)} to ${show(metric, dot.high)}.`);
    if (dot.trendAlarm) parts.push(`The last eight weeks together are at ${show(metric, dot.recent)}, outside their limits of ${show(metric, dot.recentLow)} to ${show(metric, dot.recentHigh)}.`);
    if (!isAlarm(dot)) parts.push(`Within ${show(metric, dot.low)} to ${show(metric, dot.high)}.`);
  } else {
    parts.push(dot.state === "running" ? "The period is not over yet." : "Not judged yet.");
    if (dot.open) parts.push(`The outcome of ${dot.open} of ${dot.patients} patients is still open.`);
  }
  return parts.join(" ");
}

export function ruleWords(s: RuleSettings): string {
  if (s.rule === "patient-count") return `limits from the patients behind each dot, set for ${s.falseAlarms} false alarm${s.falseAlarms === 1 ? "" : "s"} a year`;
  const plural = s.deviations === 1 ? "" : "s";
  if (s.rule === "standard-error-band") return `a fixed band of ${s.deviations} standard error${plural} of the validation value`;
  const periods = s.weeksPerDot === 1 ? "weeks" : `periods of ${s.weeksPerDot} weeks`;
  return `a fixed band of ${s.deviations} standard deviation${plural} between validation ${periods}`;
}
