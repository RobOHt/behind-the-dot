import Alert from "@mui/material/Alert";
import Box from "@mui/material/Box";
import Button from "@mui/material/Button";
import Paper from "@mui/material/Paper";
import Skeleton from "@mui/material/Skeleton";
import Table from "@mui/material/Table";
import TableBody from "@mui/material/TableBody";
import TableCell from "@mui/material/TableCell";
import TableContainer from "@mui/material/TableContainer";
import TableHead from "@mui/material/TableHead";
import TableRow from "@mui/material/TableRow";
import ToggleButton from "@mui/material/ToggleButton";
import ToggleButtonGroup from "@mui/material/ToggleButtonGroup";
import Typography from "@mui/material/Typography";
import { useQuery } from "@tanstack/react-query";
import { alertPreview, type AlertPreview } from "../api/client";
import { RulePicker } from "../components/RulePicker";
import type { Settings } from "../settings";
import { count, percent } from "../study";
import { ink } from "../theme";
import { metricWords, ruleWords, wait } from "../words";

const changes: Record<AlertPreview["changes"][number]["change"], string> = {
  second_hospital: "Patients come from a new hospital",
  labs_missing: "Lab results stop arriving",
  fahrenheit: "Temperature arrives in Fahrenheit",
};

export function Alerts({ settings, change }: { settings: Settings; change: (next: Partial<Settings>) => void }) {
  const { data, error, isPlaceholderData } = useQuery(alertPreview(settings, settings.perWeek));
  return (
    <Box sx={{ display: "grid", gap: 2.5 }}>
      <Box sx={{ maxWidth: 760 }}>
        <Typography variant="h1">Try an alert before you switch it on</Typography>
        <Typography sx={{ mt: 1.5, fontSize: 17 }}>
          The server draws a new validation set and a new year of patients, over and over, and applies your rule to each
          year. First with nothing changed, so every alarm is false. Then with something broken from July on, to see how
          long the rule takes to notice.
        </Typography>
      </Box>
      <Box sx={{ display: "grid", gap: 2, gridTemplateColumns: { xs: "minmax(0, 1fr)", md: "minmax(0, 5fr) minmax(0, 7fr)" }, alignItems: "start" }}>
        <Paper sx={{ p: 2, display: "grid", gap: 2 }}>
          <RulePicker value={settings} onChange={change} />
          <Box>
            <Typography id="per-week" sx={{ fontWeight: 600, fontSize: 15, mb: 0.5 }}>Patients admitted a week</Typography>
            <ToggleButtonGroup exclusive size="small" aria-labelledby="per-week" value={settings.perWeek} onChange={(_, v) => v && change({ perWeek: v })}>
              {([40, 80, 160] as const).map((n) => <ToggleButton key={n} value={n}>{n}</ToggleButton>)}
            </ToggleButtonGroup>
          </Box>
          <Button variant="contained" onClick={() => change({ page: "charts" })} sx={{ justifySelf: "start" }}>Use this rule on the charts</Button>
        </Paper>
        <Paper sx={{ p: 2, display: "grid", gap: 2.5 }} aria-busy={isPlaceholderData || !data} aria-live="polite">
          {error && <Alert severity="error">{error.message}</Alert>}
          {!error && (!data || isPlaceholderData) && <Playing />}
          {data && !error && !isPlaceholderData && <Result data={data} settings={settings} />}
        </Paper>
      </Box>
    </Box>
  );
}

/** Old numbers next to new settings would be wrong, so there are none until the new ones are in. */
function Playing() {
  return (
    <Box>
      <Typography variant="h2">Playing the years</Typography>
      <Typography sx={{ mt: 1 }} color="text.secondary">This takes a moment, and some seconds more if the server was asleep.</Typography>
      <Skeleton variant="rounded" height={380} sx={{ mt: 2 }} />
    </Box>
  );
}

function Result({ data, settings }: { data: AlertPreview; settings: Settings }) {
  const most = Math.max(...data.falseAlarmsByChart.map((c) => c.perYear), 0.1);
  return (
    <>
      <Box>
        <Typography variant="h2">In a year when nothing changes</Typography>
        <Typography sx={{ display: "flex", alignItems: "baseline", gap: 1.25, mt: 1, flexWrap: "wrap" }}>
          <Box component="span" data-testid="false-alarms" sx={{ fontSize: 48, fontWeight: 700, lineHeight: 1, letterSpacing: "-0.03em" }}>{count(data.falseAlarms)}</Box>
          <span>false alarms on {data.dotsPerYear} dots</span>
        </Typography>
        <Typography sx={{ mt: 1 }} color="text.secondary">
          {data.quietYears === 0 ? "Not one" : percent(data.quietYears)} of {data.years} years passed without any, using {ruleWords(settings)}.
        </Typography>
        <Box component="dl" sx={{ display: "grid", gridTemplateColumns: "auto 1fr", columnGap: 1.5, rowGap: 0.75, m: 0, mt: 1.5, fontSize: 14 }}>
          {data.falseAlarmsByChart.map((c) => (
            <Box key={c.metric} sx={{ display: "contents" }}>
              <dt>{metricWords[c.metric].name}</dt>
              <Box component="dd" sx={{ m: 0, display: "flex", alignItems: "center", gap: 1 }}>
                <Box aria-hidden sx={{ height: 10, borderRadius: "0 4px 4px 0", bgcolor: ink.line, width: `${(c.perYear / most) * 80}%`, minWidth: 2 }} />
                {count(c.perYear)}
              </Box>
            </Box>
          ))}
        </Box>
      </Box>
      <Box>
        <Typography variant="h2">When something does change</Typography>
        <TableContainer sx={{ mt: 1 }}>
          <Table size="small" sx={{ "& td, & th": { px: 1, "&:first-of-type": { pl: 0 } } }}>
            <TableHead>
              <TableRow><TableCell>From July</TableCell><TableCell>First alarm</TableCell><TableCell>Within 4 weeks</TableCell><TableCell>Chart that sees it best</TableCell></TableRow>
            </TableHead>
            <TableBody>
              {data.changes.map((c) => (
                <TableRow key={c.change}>
                  <TableCell component="th" scope="row">{changes[c.change]}</TableCell>
                  <TableCell>{c.medianDays === undefined ? "mostly never" : `after ${wait(c.medianDays)}`}</TableCell>
                  <TableCell>{percent(c.withinFourWeeks)}</TableCell>
                  <TableCell>{metricWords[c.firstChart].name}</TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </TableContainer>
        <Typography sx={{ mt: 1, fontSize: 14 }} color="text.secondary">
          The first alarm is the median over all years. It counts from the change until the alarm can be seen, with the days a
          dot waits for late outcomes. A rule that raises an alarm every week also notices everything at once, so read this
          table together with the number above it.
        </Typography>
      </Box>
    </>
  );
}
