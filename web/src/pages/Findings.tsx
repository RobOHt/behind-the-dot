import Box from "@mui/material/Box";
import Button from "@mui/material/Button";
import Link from "@mui/material/Link";
import Paper from "@mui/material/Paper";
import Table from "@mui/material/Table";
import TableBody from "@mui/material/TableBody";
import TableCell from "@mui/material/TableCell";
import TableContainer from "@mui/material/TableContainer";
import TableHead from "@mui/material/TableHead";
import TableRow from "@mui/material/TableRow";
import Typography from "@mui/material/Typography";
import type { ReactNode } from "react";
import type { MetricName } from "../api/client";
import { defaults, type Settings } from "../settings";
import { count, delay, percent, run, study, type Run } from "../study";
import { metricWords, wait } from "../words";

type Change = (next: Partial<Settings>) => void;
const metrics: MetricName[] = ["precision", "recall", "auc", "alert_rate"];
const median = (days: number | null) => (days === null ? "mostly never" : wait(days));

export function Findings({ change }: { change: Change }) {
  const mine = run("count-2-recent-8"), narrow = run("standard-error-2"), between = run("period-2"), wide = run("period-3");
  const small = run("count-2-recent-8", 40), kept = run("period-3", 40, 160), again = run("period-3", 40);
  const mondayAll = delay(0, "count_as_healthy"), monday = delay(0, "leave_out"), twoDays = delay(2, "leave_out"), week = delay(7, "leave_out");
  const { before, second_hospital: second, before_later_onset: beforeLater, second_hospital_later_onset: secondLater } = study.levels;
  const see = (name: string, to: Partial<Settings>) => (
    <Button size="small" variant="outlined" onClick={() => change({ ...defaults, open: undefined, ...to })} sx={{ mt: 1.5 }}>{name}</Button>
  );
  const compare = (rows: [string, Run][]) => (
    <Rows head={["Rule", "False alarms a year", "New hospital seen within 4 weeks", "Missing labs seen within 4 weeks"]}
      rows={rows.map(([name, r]) => [name, count(r.falseAlarms.any), percent(r.noticed.second_hospital.any.in28), percent(r.noticed.labs_missing.any.in28)])} />
  );
  return (
    <Box sx={{ display: "grid", gap: 2.5, maxWidth: 860 }}>
      <Box>
        <Typography variant="h1">What came out</Typography>
        <Typography sx={{ mt: 1.5, fontSize: 17 }}>
          I played {study.years.toLocaleString("en")} years with recorded ICU patients, 160 admissions a week and four charts
          with one dot a week each. That makes 208 dots a year. These are averages over all those years. Times count from the
          change until the alarm can be seen, with the days a dot waits for its late outcomes.
        </Typography>
      </Box>

      <Finding title="Most dots leave a narrow band with nothing wrong">
        {compare([["±2 SE of the validation value", narrow], ["±2 SD between validation weeks", between], ["±3 SD between validation weeks", wide], ["Patients behind the dot, set for 2 a year", mine]])}
        <P>
          The standard error says how well 4,000 patients pin down the validation value. It says nothing about a week with 14
          cases of sepsis. The mix-up is easy to make, because a bootstrap of the validation set reports exactly this number
          as a standard deviation. A rule that is always red also sees every change, which is why the first two rows look so
          good on the right.
        </P>
        {see("See a year of false alarms", { rule: "standard-error-band" })}
      </Finding>

      <Finding title="Three SD between weeks is about as good, if somebody keeps measuring it">
        <P>
          With the same number of patients every week, a band of ±3 SD between weeks does as well as limits counted from the
          patients. It goes wrong when a band measured with 160 patients a week is kept for a unit with 40. Measured again on
          weeks of 40 patients it is fine. The limits that count patients need no second look, and that is their advantage.
        </P>
        {compare([["±3 SD, kept from 160 a week", kept], ["±3 SD, measured again at 40", again], ["Patients behind the dot", small]])}
        <P>
          These rows are for the unit with 40 patients a week. No rule makes up for the missing patients. Both good ones find
          the new hospital within four weeks in about a third of the years, and at 160 a week in more than nine out of ten.
        </P>
      </Finding>

      <Finding title="Recall matters most and is slow to notice">
        <P>
          At the second hospital recall falls from {percent(before.recall)} to {percent(second.recall)}. That is the change that
          matters to patients, and the recall chart needs {median(mine.noticed.second_hospital.recall.median)} to raise an alarm, because it only
          has the few patients with sepsis to go by. The alert rate has all 160 and does not have to wait for outcomes. It
          raises one after {median(mine.noticed.second_hospital.alert_rate.median)}. Precision hardly changes there ({percent(before.precision)} to {percent(second.precision)}), so
          its chart is right to stay quiet. When the labs go missing, recall itself slips only
          from {percent(before.recall)} to {percent(study.levels.labs_missing.recall)}, and it raises an alarm in {percent(mine.noticed.labs_missing.recall.in182)} of the years.
        </P>
        <Rows head={["Median time to the first alarm", "New hospital", "Labs stop arriving", "Fahrenheit"]}
          rows={metrics.map((m) => [metricWords[m].name, ...(["second_hospital", "labs_missing", "fahrenheit"] as const).map((c) => median(mine.noticed[c][m].median))])} />
        {see("See the new hospital", { year: "second-hospital" })}
      </Finding>

      <Finding title="Last week usually looks worse than it was">
        <P>
          Sepsis tends to come late in a stay, and a patient without it only counts once they have left. Look at last week on
          Monday morning and precision reads {percent(monday.precision)}, for weeks that end up at {percent(monday.finalPrecision)}. If open patients count as
          healthy it even reads {percent(mondayAll.precision)}. Two days later only {percent(twoDays.open)} of the patients are open, but they
          include {percent(twoDays.septicOpen)} of the ones with sepsis, and precision still reads {percent(twoDays.precision)}. These are averages. In the year on the
          charts precision read too low on 41 of 52 Mondays.
        </P>
        <P>
          So this dashboard waits seven days, by which time it reads {percent(week.precision)}. The alert rate needs no outcome and only waits
          two, when it is at {(twoDays.alertRate * 100).toFixed(1)}% of a final {(twoDays.finalAlertRate * 100).toFixed(1)}%. Until then a dot is hollow and cannot raise an alarm.
          In a real hospital outcomes often come from billing codes and take longer than here.
        </P>
        {see("Look at a Monday morning", { asOf: "2026-06-08" })}
      </Finding>

      <Finding title="How it was done">
        <P>
          The patients are the {(20336 + 20000).toLocaleString("en")} public ICU stays of the{" "}
          <Link href="https://physionet.org/content/challenge-2019/1.0.0/">PhysioNet Challenge 2019</Link>, from two hospital
          systems. I trained a gradient boosting model on 8,000 stays of the first one. Every number here comes from the other
          stays. A patient is flagged at a score of 0.06, which I picked by hand on the validation set.
        </P>
        <P>
          Each replay draws 4,000 validation patients and a year of others from the first hospital. In the years with a change,
          the patients from July on come from the second hospital, or the same patients are scored again without lab results or
          with temperatures in Fahrenheit. The limits for a share are beta-binomial, so they include the chance in the
          validation set as well as in the dot. For the AUC they use DeLong's variance.
        </P>
      </Finding>

      <Finding title="What this does not show">
        <Box component="ul" sx={{ pl: 2.5, m: 0, mt: 1, display: "grid", gap: 0.75 }}>
          <li>The calendar is invented. In a real year patients differ between winter and summer and between units, and that alone will raise more alarms than here.</li>
          <li>The model is my own small one. Its AUC is {before.auc.toFixed(2)} at the first hospital and {second.auc.toFixed(2)} at the second. A model with other scores has other numbers.</li>
          <li>An alert counts as a catch however early it came. Some came days before the sepsis did.</li>
          <li>For {percent((before.septic - beforeLater.septic) / before.septic)} of the septic patients at the first hospital and {percent((second.septic - secondLater.septic) / second.septic)} at the second, sepsis was already near when the recording began. They are hard to catch and make part of the difference. Without them recall falls from {percent(beforeLater.recall)} to {percent(secondLater.recall)}.</li>
          <li>For patients with sepsis the recording ends about three hours after it begins, so I don't know when they really left.</li>
          <li>The AUC limits use a normal approximation, and that chart takes more than its quarter of the false alarms ({count(mine.falseAlarms.auc)} of {count(mine.falseAlarms.any)}).</li>
          <li>The idea came from public screenshots of a hospital monitoring product. I have not used it and don't know how it sets its bands.</li>
        </Box>
      </Finding>
    </Box>
  );
}

function Finding({ title, children }: { title: string; children: ReactNode }) {
  return (
    <Paper component="section" sx={{ p: { xs: 2, sm: 2.5 } }}>
      <Typography variant="h2">{title}</Typography>
      {children}
    </Paper>
  );
}

const P = ({ children }: { children: ReactNode }) => <Typography sx={{ mt: 1.25 }}>{children}</Typography>;

function Rows({ head, rows }: { head: string[]; rows: string[][] }) {
  return (
    <TableContainer sx={{ mt: 1.5 }}>
      <Table size="small" sx={{ "& td, & th": { px: 1, "&:first-of-type": { pl: 0 } } }}>
        <TableHead><TableRow>{head.map((h, i) => <TableCell key={h} align={i ? "right" : "left"}>{h}</TableCell>)}</TableRow></TableHead>
        <TableBody>
          {rows.map((r) => (
            <TableRow key={r[0]}>{r.map((c, i) => <TableCell key={head[i]} align={i ? "right" : "left"} component={i ? "td" : "th"} scope={i ? undefined : "row"}>{c}</TableCell>)}</TableRow>
          ))}
        </TableBody>
      </Table>
    </TableContainer>
  );
}
