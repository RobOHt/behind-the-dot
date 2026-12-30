import Alert from "@mui/material/Alert";
import Box from "@mui/material/Box";
import ButtonBase from "@mui/material/ButtonBase";
import Drawer from "@mui/material/Drawer";
import IconButton from "@mui/material/IconButton";
import Skeleton from "@mui/material/Skeleton";
import Typography from "@mui/material/Typography";
import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { scores, staysBehind, type Dot, type MetricName, type Stay } from "../api/client";
import { describe, groupWords, metricWords, period, relevant, show } from "../words";
import { GroupMark, PatientGrid } from "./PatientGrid";
import { ScoreLine } from "./ScoreLine";

type Props = { slug: string; asOf?: string; weeksPerDot: 1 | 2 | 4; open: { metric: MetricName; dot: Dot } | null; onClose: () => void };

export function DotDrawer({ open, onClose, ...rest }: Props) {
  return (
    <Drawer anchor="right" open={open !== null} onClose={onClose} slotProps={{ paper: { sx: { width: { xs: "100%", sm: 480 }, border: 0 }, "aria-labelledby": "dot-title" } }}>
      {open && <Behind key={`${open.metric}-${open.dot.index}`} {...open} {...rest} onClose={onClose} />}
    </Drawer>
  );
}

function Behind({ metric, dot, slug, asOf, weeksPerDot, onClose }: Omit<Props, "open"> & { metric: MetricName; dot: Dot }) {
  const { data, error } = useQuery(staysBehind(slug, dot.index, asOf, weeksPerDot));
  const groups = relevant[metric];
  // Quiet patients are never listed one by one, there are over a hundred of them and nothing happened.
  const listed = data?.filter((s) => s.group !== "quiet" && s.group !== "open" && groups.includes(s.group)) ?? [];
  const sorted = [...listed].sort((a, b) => groups.indexOf(a.group) - groups.indexOf(b.group));
  return (
    <Box sx={{ p: 2.5, display: "grid", gap: 2 }}>
      <Box sx={{ display: "flex", alignItems: "start" }}>
        <Box>
          <Typography variant="h2" id="dot-title">{metricWords[metric].name}, {period(dot)}</Typography>
          <Typography sx={{ mt: 0.5 }} color="text.secondary">{describe(metric, dot)}</Typography>
        </Box>
        <IconButton aria-label="Close" onClick={onClose} sx={{ ml: "auto", mt: -0.5 }}><svg width="20" height="20" viewBox="0 0 20 20" aria-hidden><path d="M4 4l12 12M16 4L4 16" stroke="currentColor" strokeWidth="2" /></svg></IconButton>
      </Box>
      {dot.hits !== undefined && dot.size > 0 && metric !== "alert_rate" && (
        <Typography sx={{ bgcolor: "background.default", borderRadius: 2, p: 1.5 }}>
          One patient more or less moves this dot by {metric === "auc" ? `up to ${show(metric, 1 / dot.size)}` : `${Math.round(100 / dot.size)} points`}.
        </Typography>
      )}
      {error && <Alert severity="error">{error.message}</Alert>}
      {!data && !error && <Skeleton variant="rounded" height={220} />}
      {data && <PatientGrid stays={data} groups={groups} />}
      {sorted.length > 0 && (
        <Box>
          <Typography variant="h3" sx={{ mb: 0.5 }}>One by one</Typography>
          <Box component="ul" sx={{ listStyle: "none", p: 0, m: 0 }}>
            {sorted.map((s) => <Patient key={s.id} stay={s} asOf={asOf} />)}
          </Box>
        </Box>
      )}
    </Box>
  );
}

function Patient({ stay, asOf }: { stay: Stay; asOf?: string }) {
  const [open, setOpen] = useState(false);
  const { data, error } = useQuery({ ...scores(stay.id, asOf), enabled: open });
  const story = [
    stay.flaggedAtHour ? `alert in hour ${stay.flaggedAtHour}` : `no alert, highest score ${stay.peak.toFixed(3)}`,
    stay.onsetHour ? `sepsis in hour ${stay.onsetHour}` : `left after ${stay.hours} hours`,
  ].join(", ");
  return (
    <Box component="li" sx={{ borderTop: "1px solid", borderColor: "divider" }}>
      <ButtonBase onClick={() => setOpen(!open)} aria-expanded={open} sx={{ width: "100%", justifyContent: "start", textAlign: "left", gap: 1.25, py: 1, font: "inherit", fontSize: 14 }}>
        <GroupMark group={stay.group} size={14} />
        <Box component="span"><b>{groupWords[stay.group].name}</b>, {story}</Box>
      </ButtonBase>
      {open && (
        <Box sx={{ pb: 1.5 }}>
          {error ? <Alert severity="error">{error.message}</Alert> : data ? <ScoreLine scores={data.scores} threshold={data.threshold} onsetHour={data.onsetHour} flaggedAtHour={stay.flaggedAtHour} /> : <Skeleton variant="rounded" height={120} />}
        </Box>
      )}
    </Box>
  );
}
