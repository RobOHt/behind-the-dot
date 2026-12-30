import Alert from "@mui/material/Alert";
import Box from "@mui/material/Box";
import Button from "@mui/material/Button";
import Collapse from "@mui/material/Collapse";
import Paper from "@mui/material/Paper";
import Skeleton from "@mui/material/Skeleton";
import ToggleButton from "@mui/material/ToggleButton";
import ToggleButtonGroup from "@mui/material/ToggleButtonGroup";
import Typography from "@mui/material/Typography";
import { useQuery } from "@tanstack/react-query";
import { useCallback, useState } from "react";
import { cohorts, dashboard, type RuleSettings } from "../api/client";
import { ChartCard } from "../components/ChartCard";
import { countAlarms } from "../components/ControlChart";
import { DotDrawer } from "../components/DotDrawer";
import { RulePicker } from "../components/RulePicker";
import { TimeTravel } from "../components/TimeTravel";
import type { Settings } from "../settings";
import { addDays, ruleWords } from "../words";

type Props = { settings: Settings; change: (next: Partial<Settings>) => void };

const presets: { name: string; to: Partial<RuleSettings> }[] = [
  { name: "Patients behind the dot", to: { rule: "patient-count", falseAlarms: 2, recentWeeks: 8 } },
  { name: "±2 SD between weeks", to: { rule: "period-band", deviations: 2 } },
  { name: "±2 SE of the validation value", to: { rule: "standard-error-band", deviations: 2 } },
];
const matches = (s: RuleSettings, to: Partial<RuleSettings>) => Object.entries(to).every(([k, v]) => s[k as keyof RuleSettings] === v);

export function Charts({ settings, change }: Props) {
  const list = useQuery(cohorts);
  const year = list.data?.find((c) => c.slug === settings.year) ?? list.data?.[0];
  const first = year && addDays(year.firstDay, 1);
  // An address can name any day. Outside the year the charts show the nearest day they have.
  const asOf = settings.asOf && year && first ? (settings.asOf >= year.lastDay ? undefined : settings.asOf < first ? first : settings.asOf) : undefined;
  const { data, error, isPlaceholderData } = useQuery({ ...dashboard(year?.slug ?? "", asOf, settings), enabled: !!year });
  // Only charts that belong to the settings above them can be clicked or counted.
  const current = isPlaceholderData ? undefined : data;
  const chart = settings.open && current?.charts.find((c) => c.metric === settings.open!.metric);
  const dot = chart?.dots[settings.open!.index];
  const [more, setMore] = useState(false);
  const lastDay = year?.lastDay;
  const travel = useCallback((day: string) => change({ asOf: day === lastDay ? undefined : day }), [change, lastDay]);
  const problem = list.error ?? error;
  const alarms = current?.charts.reduce((n, c) => n + countAlarms(c.dots), 0) ?? 0;
  const judged = current?.charts.reduce((n, c) => n + c.dots.filter((d) => d.state === "judged").length, 0) ?? 0;
  const preset = presets.findIndex((p) => matches(settings, p.to));

  return (
    <Box sx={{ display: "grid", gap: 2.5 }}>
      <Box sx={{ maxWidth: 760 }}>
        <Typography variant="h1">How many patients are behind this dot?</Typography>
        <Typography sx={{ mt: 1.5, fontSize: 17 }}>
          A sepsis model scores every patient in an ICU that admits 160 a week. In a normal week about 14 of them have
          sepsis, so one missed patient moves the recall chart by seven points. Pick a rule and see which dots it calls an
          alarm, then click a dot to meet the patients behind it.
        </Typography>
      </Box>
      <Paper sx={{ p: { xs: 1.5, sm: 2 }, display: "grid", gap: 2 }}>
        <Box sx={{ display: "grid", gap: 2, gridTemplateColumns: { md: "auto 1fr" }, columnGap: 4 }}>
          <Box>
            <Typography id="year" sx={{ fontWeight: 600, mb: 0.75 }}>What happens in July</Typography>
            <ToggleButtonGroup exclusive color="primary" size="small" aria-labelledby="year" value={year?.slug ?? null} onChange={(_, v) => v && change({ year: v, open: undefined })}>
              {list.data?.map((c) => <ToggleButton key={c.slug} value={c.slug}>{c.name}</ToggleButton>) ?? <Skeleton width={380} height={36} />}
            </ToggleButtonGroup>
          </Box>
          <Box>
            <Typography id="alarm-rule" sx={{ fontWeight: 600, mb: 0.75 }}>What counts as an alarm</Typography>
            <Box sx={{ display: "flex", flexWrap: "wrap", gap: 1 }}>
              <ToggleButtonGroup exclusive color="primary" size="small" aria-labelledby="alarm-rule" value={preset} onChange={(_, v) => v !== null && change(presets[v as number]!.to)}>
                {presets.map((p, i) => <ToggleButton key={p.name} value={i}>{p.name}</ToggleButton>)}
              </ToggleButtonGroup>
              <Button size="small" onClick={() => setMore(!more)} aria-expanded={more}>{more ? "Fewer settings" : "More settings"}</Button>
            </Box>
          </Box>
        </Box>
        <Collapse in={more} unmountOnExit>
          <Box sx={{ maxWidth: 620 }}><RulePicker value={settings} onChange={change} /></Box>
        </Collapse>
        {year && first && <TimeTravel first={first} last={year.lastDay} value={asOf ?? year.lastDay} onChange={travel} />}
        <Typography aria-live="polite" data-testid="summary" sx={{ minHeight: 48 }}>
          {year?.story}{" "}
          {current ? (
            <>
              With {ruleWords(settings)}, <b>{alarms} of {judged} judged dots</b> {alarms === 1 ? "is an alarm" : "are alarms"}.
            </>
          ) : !problem && "Loading the charts, which takes some seconds if the server was asleep."}
        </Typography>
      </Paper>
      {problem && <Alert severity="error">The charts could not be loaded. {problem.message}</Alert>}
      <Box sx={{ display: "grid", gap: 2, gridTemplateColumns: { xs: "minmax(0, 1fr)", md: "repeat(2, minmax(0, 1fr))" }, opacity: isPlaceholderData ? 0.45 : 1, transition: "opacity .15s .1s", pointerEvents: isPlaceholderData ? "none" : undefined }} aria-busy={isPlaceholderData} inert={isPlaceholderData}>
        {data && year
          ? data.charts.map((c) => <ChartCard key={c.metric} chart={c} year={year} lastDay={addDays(year.lastDay, -14)} onOpen={(index) => change({ open: { metric: c.metric, index } })} />)
          : !problem && Array.from({ length: 4 }, (_, i) => <Skeleton key={i} variant="rounded" height={350} />)}
      </Box>
      <Legend />
      {year && <DotDrawer slug={year.slug} asOf={asOf} weeksPerDot={settings.weeksPerDot} open={chart && dot && { metric: chart.metric, dot }} onClose={() => change({ open: undefined })} />}
    </Box>
  );
}

function Legend() {
  const item = (mark: React.ReactNode, text: string) => (
    <Box component="li" key={text} sx={{ display: "flex", gap: 1, alignItems: "center" }}><svg width="16" height="16" aria-hidden>{mark}</svg>{text}</Box>
  );
  return (
    <Box component="ul" aria-label="Legend" sx={{ listStyle: "none", p: 0, m: 0, display: "flex", flexWrap: "wrap", columnGap: 3, rowGap: 0.5, fontSize: 14, color: "text.secondary" }}>
      {item(<circle cx="8" cy="8" r="4" fill="#2a62b8" />, "unremarkable")}
      {item(<path d="M8 2 14 8 8 14 2 8Z" fill="#c62828" />, "outside its limits")}
      {item(<circle cx="8" cy="8" r="4.5" fill="#fff" stroke="#c62828" strokeWidth="2.4" />, "last 8 weeks together outside theirs")}
      {item(<circle cx="8" cy="8" r="4.5" fill="#fff" stroke="#2a62b8" strokeWidth="1.5" strokeDasharray="2 1.5" />, "not judged yet, that comes two days after the period for the alert rate and seven days for the others")}
      {item(<rect y="2" width="16" height="12" fill="#e4ecf8" />, "limits")}
      {item(<line x1="0" x2="16" y1="8" y2="8" stroke="#6b7a90" strokeDasharray="2 4" />, "value on the validation set")}
    </Box>
  );
}
