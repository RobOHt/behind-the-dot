import Box from "@mui/material/Box";
import { ink } from "../theme";
import { useWidth } from "../useWidth";

type Props = { scores: { hour: number; score: number }[]; threshold: number; onsetHour?: number; flaggedAtHour?: number };

/** What the model said about one patient. The scale is a square root, because most scores are close to zero. */
export function ScoreLine({ scores, threshold, onsetHour, flaggedAtHour }: Props) {
  const [ref, width] = useWidth<HTMLDivElement>(380);
  const height = 120, left = 34, right = 8, top = 16, bottom = 22;
  const hours = Math.max(scores.at(-1)?.hour ?? 0, onsetHour ?? 0, 2);
  const highest = Math.max(...scores.map((s) => s.score));
  const high = Math.max(0.12, highest);
  const x = (h: number) => left + ((h - 1) / (hours - 1)) * (width - left - right);
  const y = (v: number) => top + (1 - Math.sqrt(v / high)) * (height - top - bottom);
  const label = `Hourly scores up to hour ${scores.at(-1)?.hour}, highest ${highest.toFixed(2)}, alert from ${threshold}.`
    + (flaggedAtHour ? ` First alert in hour ${flaggedAtHour}.` : " No alert.") + (onsetHour ? ` Sepsis began in hour ${onsetHour}.` : "");
  return (
    <Box ref={ref}>
      <svg width={width} height={height} role="img" aria-label={label} style={{ display: "block" }}>
        <line x1={left} x2={width - right} y1={y(0)} y2={y(0)} stroke={ink.grid} />
        <line x1={left} x2={width - right} y1={y(threshold)} y2={y(threshold)} stroke={ink.expected} strokeDasharray="2 4" />
        <text x={left - 4} y={y(threshold) + 4} fontSize={11} textAnchor="end" fill={ink.soft}>{threshold}</text>
        <text x={left - 4} y={y(0) + 4} fontSize={11} textAnchor="end" fill={ink.soft}>0</text>
        {onsetHour && (
          <g>
            <line x1={x(onsetHour)} x2={x(onsetHour)} y1={top - 2} y2={y(0)} stroke={ink.alarm} />
            <text x={x(onsetHour) - 4} y={top + 6} textAnchor={x(onsetHour) > 90 ? "end" : "start"} dx={x(onsetHour) > 90 ? 0 : 8} fontSize={11} fill={ink.text}>sepsis begins</text>
          </g>
        )}
        <polyline points={scores.map((s) => `${x(s.hour).toFixed(1)},${y(s.score).toFixed(1)}`).join(" ")} fill="none" stroke={ink.line} strokeWidth={2} strokeLinejoin="round" />
        {flaggedAtHour && <circle cx={x(flaggedAtHour)} cy={y(scores.find((s) => s.hour === flaggedAtHour)?.score ?? 0)} r={4.5} fill={ink.line} stroke="#fff" strokeWidth={2} />}
        <text x={left} y={height - 5} fontSize={11} fill={ink.soft}>hour 1</text>
        <text x={width - right} y={height - 5} fontSize={11} textAnchor="end" fill={ink.soft}>hour {hours}</text>
      </svg>
    </Box>
  );
}
