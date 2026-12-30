import Box from "@mui/material/Box";
import { useId, useState, type KeyboardEvent, type PointerEvent } from "react";
import type { Dot, MetricName } from "../api/client";
import { ink } from "../theme";
import { useWidth } from "../useWidth";
import { daysBetween, describe, isAlarm, metricWords, shortDay, show } from "../words";

type Props = {
  metric: MetricName;
  expected: number;
  dots: Dot[];
  /** First and last day of the year, so that the axis stays put while time moves. */
  firstDay: string;
  lastDay: string;
  changedOn?: string;
  changeName?: string;
  height?: number;
  onOpen?: (index: number) => void;
};

const pad = { left: 38, right: 10, top: 14, bottom: 24 };

/**
 * One metric over the year. The band is what is unremarkable for the number of patients behind each dot, so it can be
 * a different one for every dot. The chart is a single stop for the keyboard, arrow keys move between the dots.
 */
export function ControlChart({ metric, expected, dots, firstDay, lastDay, changedOn, changeName, height = 230, onOpen }: Props) {
  const [ref, width] = useWidth<HTMLDivElement>();
  const [active, setActive] = useState<number | null>(null);
  const [focused, setFocused] = useState(false);
  const tip = useId();
  const { low, high, name } = metricWords[metric];
  const days = daysBetween(firstDay, lastDay);
  const x = (day: string, plus = 0) => pad.left + ((daysBetween(firstDay, day) + plus) / days) * (width - pad.left - pad.right);
  const y = (v: number) => pad.top + (1 - (Math.min(high, Math.max(low, v)) - low) / (high - low)) * (height - pad.top - pad.bottom);
  const middle = (d: Dot) => (x(d.from) + x(d.to)) / 2;
  const step = high - low === 1 ? 0.25 : 0.2;
  const ticks = Array.from({ length: Math.round((high - low) / step) + 1 }, (_, i) => low + i * step);
  const months = monthStarts(firstDay, lastDay, width < 420 ? 3 : 2);
  const shown = active === null ? undefined : dots[active];

  const lines: string[] = [];
  let run: string[] = [];
  for (const d of dots) {
    if (d.value === undefined) {
      if (run.length) lines.push(run.join(" "));
      run = [];
    } else run.push(`${middle(d).toFixed(1)},${y(d.value).toFixed(1)}`);
  }
  if (run.length) lines.push(run.join(" "));

  const nearest = (e: PointerEvent<SVGSVGElement>) => {
    if (!dots.length) return null;
    const px = e.clientX - e.currentTarget.getBoundingClientRect().left;
    let best = 0;
    for (let i = 1; i < dots.length; i++) if (Math.abs(middle(dots[i]!) - px) < Math.abs(middle(dots[best]!) - px)) best = i;
    return best;
  };
  const keys = (e: KeyboardEvent) => {
    const at = active ?? dots.length - 1;
    const to = { ArrowLeft: at - 1, ArrowRight: at + 1, Home: 0, End: dots.length - 1 }[e.key];
    if (to !== undefined) {
      e.preventDefault();
      setActive(Math.min(dots.length - 1, Math.max(0, to)));
    } else if ((e.key === "Enter" || e.key === " ") && dots.length) {
      e.preventDefault();
      onOpen?.(at);
    } else if (e.key === "Escape") setActive(null);
  };

  return (
    <Box ref={ref} sx={{ position: "relative", width: "100%" }}>
      <Box
        component="svg" width={width} height={height} viewBox={`0 0 ${width} ${height}`}
        role="application" tabIndex={0} aria-describedby={tip}
        aria-label={`${name} chart with ${dots.length} dots. Use the arrow keys to move and Enter to see the patients.`}
        onKeyDown={keys}
        onFocus={(e) => { if (e.currentTarget.matches(":focus-visible")) { setFocused(true); setActive((a) => a ?? dots.length - 1); } }}
        onBlur={() => { setFocused(false); setActive(null); }}
        onPointerMove={(e) => setActive(nearest(e))}
        onPointerLeave={() => !focused && setActive(null)}
        onClick={(e) => { const i = nearest(e as unknown as PointerEvent<SVGSVGElement>); if (i !== null) onOpen?.(i); }}
        sx={{ display: "block", cursor: onOpen ? "pointer" : "default", touchAction: "pan-y", borderRadius: 1, "&:focus-visible": { outline: `2px solid ${ink.line}`, outlineOffset: 2 }, "&:focus:not(:focus-visible)": { outline: "none" } }}
      >
        {ticks.map((t) => (
          <g key={t}>
            <line x1={pad.left} x2={width - pad.right} y1={y(t)} y2={y(t)} stroke={ink.grid} />
            <text x={pad.left - 6} y={y(t) + 4} textAnchor="end" fontSize={11} fill={ink.soft}>{show(metric, t)}</text>
          </g>
        ))}
        {months.map((m) => (
          <text key={m} x={x(m)} y={height - 6} fontSize={11} fill={ink.soft}>{shortDay(m).replace(/[. ].*$/, "")}</text>
        ))}
        <g data-part="limits">
          {dots.map((d) => (
            <rect key={d.index} x={x(d.from)} width={Math.max(0.5, x(d.to) - x(d.from))} y={y(d.high)} height={Math.max(1, y(d.low) - y(d.high))} fill={ink.band} />
          ))}
        </g>
        <line x1={pad.left} x2={width - pad.right} y1={y(expected)} y2={y(expected)} stroke={ink.expected} strokeDasharray="2 4" />
        {changedOn && (
          <g>
            <line x1={x(changedOn)} x2={x(changedOn)} y1={pad.top - 6} y2={height - pad.bottom} stroke={ink.text} />
            <text x={x(changedOn) + 5} y={pad.top + 2} fontSize={11} fontWeight={600} fill={ink.text}>{changeName}</text>
          </g>
        )}
        {lines.map((points) => <polyline key={points.slice(0, 24)} points={points} fill="none" stroke={ink.line} strokeWidth={1.5} strokeOpacity={0.45} strokeLinejoin="round" />)}
        {shown && <line x1={middle(shown)} x2={middle(shown)} y1={pad.top} y2={height - pad.bottom} stroke={ink.soft} strokeWidth={1} />}
        {dots.map((d, i) => d.value !== undefined && <Mark key={d.index} dot={d} x={middle(d)} y={y(d.value)} big={i === active} />)}
      </Box>
      <Box
        id={tip} role="status" aria-live={focused ? "polite" : "off"}
        sx={shown ? {
          position: "absolute", zIndex: 2, pointerEvents: "none", bottom: height - 6, maxWidth: 270, px: 1.25, py: 0.75, borderRadius: 1.5,
          bgcolor: ink.text, color: "#fff", fontSize: 13, lineHeight: 1.4, left: Math.min(Math.max(0, middle(shown) - 135), Math.max(0, width - 270)), width: "max-content",
        } : { position: "absolute", width: 1, height: 1, overflow: "hidden" }}
      >
        {shown && describe(metric, shown)}
      </Box>
    </Box>
  );
}

/** Judged dots are filled, the others hollow. An alarm is a diamond as well as red. */
function Mark({ dot, x, y, big }: { dot: Dot; x: number; y: number; big: boolean }) {
  const r = big ? 5.5 : 3.6;
  if (dot.alarm) {
    const s = r + 1.8;
    return <path data-mark="alarm" d={`M${x},${y - s}L${x + s},${y}L${x},${y + s}L${x - s},${y}Z`} fill={ink.alarm} stroke="#fff" />;
  }
  if (dot.trendAlarm) return <circle data-mark="trend" cx={x} cy={y} r={r + 0.4} fill="#fff" stroke={ink.alarm} strokeWidth={2.4} />;
  return dot.state === "judged"
    ? <circle data-mark="fine" cx={x} cy={y} r={r} fill={ink.line} stroke="#fff" />
    : <circle data-mark="open" cx={x} cy={y} r={r} fill="#fff" stroke={ink.line} strokeWidth={1.5} strokeDasharray="2 1.5" />;
}

function monthStarts(from: string, to: string, step: number) {
  const out: string[] = [];
  const d = new Date(`${from.slice(0, 7)}-01T00:00:00Z`);
  for (d.setUTCMonth(d.getUTCMonth() + 1); d.toISOString().slice(0, 10) < to; d.setUTCMonth(d.getUTCMonth() + step)) out.push(d.toISOString().slice(0, 10));
  return daysBetween(out.at(-1) ?? from, to) < 25 ? out.slice(0, -1) : out;
}

export const countAlarms = (dots: Dot[]) => dots.filter(isAlarm).length;
