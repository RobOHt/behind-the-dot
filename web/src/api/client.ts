import { keepPreviousData, queryOptions } from "@tanstack/react-query";
import createClient from "openapi-fetch";
import type { components, paths } from "./schema";

type Schemas = components["schemas"];
export type Cohort = Schemas["Cohort"];
export type Dashboard = Schemas["Dashboard"];
export type Chart = Schemas["Chart"];
export type Dot = Schemas["Dot"];
export type Stay = Schemas["Stay"];
export type StayGroup = Schemas["StayGroup"];
export type MetricName = Schemas["MetricName"];
export type AlertPreview = Schemas["AlertPreview"];
export type RuleKind = Schemas["RuleKind"];

export type RuleSettings = {
  rule: RuleKind;
  deviations: 1 | 2 | 3;
  falseAlarms: number;
  recentWeeks: 0 | 8;
  weeksPerDot: 1 | 2 | 4;
};

const client = createClient<paths>({ baseUrl: globalThis.location?.origin ?? "http://localhost" });

async function take<T>(call: Promise<{ data?: T; error?: unknown; response: Response }>): Promise<T> {
  const { data, error, response } = await call;
  if (data !== undefined) return data;
  const detail = (error as { detail?: string } | undefined)?.detail;
  throw new Error(detail ?? `The server answered with ${response.status}.`);
}

/** Only the settings the chosen rule uses, so that the same question always has the same address. */
export function ruleQuery(s: RuleSettings) {
  const { rule, weeksPerDot } = s;
  return rule === "patient-count"
    ? { rule, weeksPerDot, falseAlarms: s.falseAlarms, recentWeeks: s.recentWeeks }
    : { rule, weeksPerDot, deviations: s.deviations };
}

// What was known on a day never changes, so nothing has to be fetched twice.
const forever = { staleTime: Infinity, gcTime: 30 * 60_000 };

export const cohorts = queryOptions({
  queryKey: ["cohorts"],
  queryFn: ({ signal }) => take(client.GET("/api/cohorts", { signal })),
  ...forever,
});

export const dashboard = (slug: string, asOf: string | undefined, settings: RuleSettings) => {
  const query = { ...ruleQuery(settings), ...(asOf ? { asOf } : {}) };
  return queryOptions({
    queryKey: ["dashboard", slug, query],
    queryFn: ({ signal }) => take(client.GET("/api/cohorts/{slug}/dashboard", { params: { path: { slug }, query }, signal })),
    placeholderData: keepPreviousData,
    ...forever,
  });
};

export const staysBehind = (slug: string, index: number, asOf: string | undefined, weeksPerDot: 1 | 2 | 4) => {
  const query = { weeksPerDot, ...(asOf ? { asOf } : {}) };
  return queryOptions({
    queryKey: ["stays", slug, index, query],
    queryFn: ({ signal }) =>
      take(client.GET("/api/cohorts/{slug}/dots/{index}/stays", { params: { path: { slug, index }, query }, signal })),
    ...forever,
  });
};

export const scores = (id: number, asOf: string | undefined) =>
  queryOptions({
    queryKey: ["scores", id, asOf],
    queryFn: ({ signal }) =>
      take(client.GET("/api/stays/{id}/scores", { params: { path: { id }, query: asOf ? { asOf } : {} }, signal })),
    ...forever,
  });

export const alertPreview = (settings: RuleSettings, patientsPerWeek: 40 | 80 | 160) => {
  const query = { ...ruleQuery(settings), patientsPerWeek };
  return queryOptions({
    queryKey: ["preview", query],
    queryFn: ({ signal }) => take(client.GET("/api/alert-preview", { params: { query }, signal })),
    placeholderData: keepPreviousData,
    ...forever,
  });
};
