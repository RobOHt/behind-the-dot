import Box from "@mui/material/Box";
import Button from "@mui/material/Button";
import Slider from "@mui/material/Slider";
import Typography from "@mui/material/Typography";
import { useEffect, useState } from "react";
import { addDays, daysBetween, longDay } from "../words";

type Props = { first: string; last: string; value: string; onChange: (day: string) => void };

/** Shows the charts as they looked on an earlier day, with only what was known then. */
export function TimeTravel({ first, last, value, onChange }: Props) {
  const max = daysBetween(first, last);
  const [day, setDay] = useState(daysBetween(first, value));
  useEffect(() => setDay(daysBetween(first, value)), [first, value]);
  useEffect(() => {
    const picked = addDays(first, day);
    if (picked === value) return;
    const wait = setTimeout(() => onChange(picked), 120);
    return () => clearTimeout(wait);
  }, [day, first, value, onChange]);
  const set = (d: number) => setDay(Math.min(max, Math.max(1, d)));
  return (
    <Box sx={{ display: "flex", alignItems: "center", columnGap: 2, flexWrap: "wrap" }}>
      <Typography id="asof" sx={{ fontWeight: 600, minWidth: 250 }}>As it looked on {longDay(addDays(first, day))}</Typography>
      <Box sx={{ flex: "1 1 260px", px: 1, display: "flex" }}>
        <Slider size="small" aria-labelledby="asof" min={1} max={max} value={day} onChange={(_, v) => set(v as number)} getAriaValueText={(v) => longDay(addDays(first, v))} />
      </Box>
      <Box sx={{ display: "flex", gap: 0.5 }}>
        <Button size="small" onClick={() => set(day - 7)} disabled={day <= 1}>Week back</Button>
        <Button size="small" onClick={() => set(day + 7)} disabled={day >= max}>Week on</Button>
        <Button size="small" onClick={() => set(max)} disabled={day >= max}>Whole year</Button>
      </Box>
    </Box>
  );
}
