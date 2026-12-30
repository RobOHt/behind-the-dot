import Box from "@mui/material/Box";
import Button from "@mui/material/Button";
import Paper from "@mui/material/Paper";
import Table from "@mui/material/Table";
import TableBody from "@mui/material/TableBody";
import TableCell from "@mui/material/TableCell";
import TableHead from "@mui/material/TableHead";
import TableRow from "@mui/material/TableRow";
import Typography from "@mui/material/Typography";
import { useState } from "react";
import type { Chart, Cohort } from "../api/client";
import { ink } from "../theme";
import { isAlarm, metricWords, period, show } from "../words";
import { ControlChart, countAlarms } from "./ControlChart";

type Props = { chart: Chart; year: Cohort; lastDay: string; onOpen: (index: number) => void };

export function ChartCard({ chart, year, lastDay, onOpen }: Props) {
  const [table, setTable] = useState(false);
  const { metric, dots } = chart;
  const words = metricWords[metric];
  const last = dots.findLast((d) => d.state === "judged");
  const alarms = countAlarms(dots);
  return (
    <Paper component="section" aria-labelledby={`h-${metric}`} sx={{ p: { xs: 1.5, sm: 2 }, minWidth: 0 }}>
      <Box sx={{ display: "flex", gap: 1, alignItems: "baseline", flexWrap: "wrap" }}>
        <Typography variant="h3" component="h2" id={`h-${metric}`}>{words.name}</Typography>
        <Typography component="span" data-testid={`alarms-${metric}`} sx={{ fontSize: 14, fontWeight: 600, color: alarms ? ink.alarm : "text.secondary" }}>
          {alarms === 0 ? "no alarms" : alarms === 1 ? "1 alarm" : `${alarms} alarms`}
        </Typography>
        <Button size="small" onClick={() => setTable(!table)} aria-pressed={table} sx={{ ml: "auto", minWidth: 0, py: 0 }}>{table ? "Chart" : "Table"}</Button>
      </Box>
      <Typography sx={{ fontSize: 14, color: "text.secondary", minHeight: { md: 40 } }}>{words.about}</Typography>
      <Typography sx={{ fontSize: 14, mt: 0.5, mb: 1 }}>
        {last ? (
          <>Last judged <b>{show(metric, last.value)}</b>, {last.hits === undefined ? `from ${last.size} ${words.who}` : `${last.hits} of ${last.size} ${words.who}`}</>
        ) : "Nothing judged yet"}
      </Typography>
      {table ? (
        <Box sx={{ maxHeight: 300, overflow: "auto" }} tabIndex={0} role="region" aria-label={`${words.name} as a table`}>
          <Table size="small" stickyHeader>
            <TableHead>
              <TableRow><TableCell>Period</TableCell><TableCell align="right">Value</TableCell><TableCell align="right">{words.who[0]!.toUpperCase() + words.who.slice(1)}</TableCell><TableCell align="right">Limits</TableCell><TableCell>State</TableCell></TableRow>
            </TableHead>
            <TableBody>
              {dots.map((d) => (
                <TableRow key={d.index}>
                  <TableCell><Button size="small" sx={{ p: 0, whiteSpace: "nowrap" }} onClick={() => onOpen(d.index)}>{period(d)}</Button></TableCell>
                  <TableCell align="right">{show(metric, d.value)}</TableCell>
                  <TableCell align="right">{d.size}</TableCell>
                  <TableCell align="right" sx={{ whiteSpace: "nowrap" }}>{show(metric, d.low)} to {show(metric, d.high)}</TableCell>
                  <TableCell sx={{ color: isAlarm(d) ? ink.alarm : undefined }}>{d.alarm ? "Alarm" : d.trendAlarm ? "Alarm, last 8 weeks" : d.state === "judged" ? "Fine" : "Not judged yet"}</TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </Box>
      ) : (
        <ControlChart metric={metric} expected={chart.expected} dots={dots} firstDay={year.firstDay} lastDay={lastDay} changedOn={year.changedOn} changeName={year.changedOn && year.name} onOpen={onOpen} />
      )}
    </Paper>
  );
}
