/** The questions the API knows. Everything else is refused here, without waking the container. */
const paths = [
  /^\/api\/cohorts$/,
  /^\/api\/cohorts\/[a-z-]{1,40}\/dashboard$/,
  /^\/api\/cohorts\/[a-z-]{1,40}\/dots\/\d{1,2}\/stays$/,
  /^\/api\/stays\/\d{1,7}\/scores$/,
  /^\/api\/alert-preview$/,
];
const names = ["asOf", "deviations", "falseAlarms", "patientsPerWeek", "recentWeeks", "rule", "weeksPerDot"];

/** The same question always gets the same address, whatever the order of its parts. Null if it is not one of ours. */
export function question(url: URL): string | null {
  if (!paths.some((p) => p.test(url.pathname))) return null;
  const known = names.flatMap((n) => {
    const v = url.searchParams.get(n);
    return v === null ? [] : [`${n}=${encodeURIComponent(v.slice(0, 40))}`];
  });
  return url.pathname + (known.length ? `?${known.join("&")}` : "");
}

/** Where the recorded answer to a question is kept. */
export const recordedAt = (q: string) => `/recorded/${q.slice(5).replace(/[^A-Za-z0-9.-]+/g, "_")}.json`;
