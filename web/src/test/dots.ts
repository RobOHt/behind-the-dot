import type { Dot } from "../api/client";
import { addDays } from "../words";

/** Made up dots for tests and Storybook. */
export function dot(index: number, more: Partial<Dot> = {}): Dot {
  const from = addDays("2026-01-05", index * 7);
  return {
    index, from, to: addDays(from, 7), patients: 160, open: 0, size: 14, hits: 8, value: 8 / 14,
    state: "judged", low: 0.21, high: 0.93, alarm: false, trendAlarm: false, ...more,
  };
}

const hits = [8, 9, 7, 10, 6, 8, 9, 11, 7, 8, 6, 9, 8, 7, 10, 8];
export const calm = hits.map((h, i) => dot(i, { hits: h, value: h / 14 }));
export const worse = [
  ...calm.slice(0, 9),
  ...[4, 3, 5].map((h, i) => dot(9 + i, { hits: h, value: h / 14 })),
  dot(12, { hits: 1, value: 1 / 14, alarm: true }),
  dot(13, { hits: 5, value: 5 / 14, trendAlarm: true, recent: 0.35, recentLow: 0.42, recentHigh: 0.78 }),
  dot(14, { hits: 3, size: 10, value: 0.3, state: "waiting", open: 6 }),
  dot(15, { hits: 1, size: 4, value: 0.25, state: "running", open: 31, patients: 60, low: 0, high: 1 }),
];
