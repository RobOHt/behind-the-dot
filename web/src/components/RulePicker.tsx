import Box from "@mui/material/Box";
import FormControl from "@mui/material/FormControl";
import FormControlLabel from "@mui/material/FormControlLabel";
import FormLabel from "@mui/material/FormLabel";
import Radio from "@mui/material/Radio";
import RadioGroup from "@mui/material/RadioGroup";
import Slider from "@mui/material/Slider";
import Switch from "@mui/material/Switch";
import ToggleButton from "@mui/material/ToggleButton";
import ToggleButtonGroup from "@mui/material/ToggleButtonGroup";
import Typography from "@mui/material/Typography";
import { useEffect, useState } from "react";
import type { RuleKind, RuleSettings } from "../api/client";

const kinds: { kind: RuleKind; name: string; about: string }[] = [
  { kind: "patient-count", name: "Limits for the patients behind each dot", about: "Wider for a dot with 10 patients than for one with 100." },
  { kind: "period-band", name: "Fixed band, measured between weeks", about: "Validation value plus or minus the standard deviation between validation periods as long as a dot." },
  { kind: "standard-error-band", name: "Fixed band, from the error of the validation value", about: "Validation value plus or minus its standard error. A bootstrap of the validation set reports this number as a standard deviation." },
];

type Props = { value: RuleSettings; onChange: (next: Partial<RuleSettings>) => void };

export function RulePicker({ value, onChange }: Props) {
  const [budget, setBudget] = useState(value.falseAlarms);
  useEffect(() => setBudget(value.falseAlarms), [value.falseAlarms]);
  return (
    <Box sx={{ display: "grid", gap: 2 }}>
      <FormControl>
        <FormLabel id="rule" sx={{ fontWeight: 600 }}>When is a dot an alarm?</FormLabel>
        <RadioGroup aria-labelledby="rule" value={value.rule} onChange={(_, v) => onChange({ rule: v as RuleKind })}>
          {kinds.map((k) => (
            <FormControlLabel key={k.kind} value={k.kind} control={<Radio size="small" />} sx={{ alignItems: "start", mt: 0.5, "& .MuiRadio-root": { pt: 0.4 } }}
              label={<><Typography component="span" sx={{ display: "block", fontWeight: 600, fontSize: 15 }}>{k.name}</Typography><Typography component="span" sx={{ fontSize: 14, color: "text.secondary" }}>{k.about}</Typography></>} />
          ))}
        </RadioGroup>
      </FormControl>
      {value.rule === "patient-count" ? (
        <>
          <Box>
            <Typography id="budget" sx={{ fontWeight: 600, fontSize: 15 }}>False alarms I can live with: {budget} a year</Typography>
            <Typography sx={{ fontSize: 14, color: "text.secondary" }}>All four charts together. The limits follow from this number.</Typography>
            <Box sx={{ px: 1 }}>
              <Slider aria-labelledby="budget" min={0.5} max={12} step={0.5} value={budget} onChange={(_, v) => setBudget(v as number)} onChangeCommitted={(_, v) => onChange({ falseAlarms: v as number })} />
            </Box>
          </Box>
          <FormControlLabel control={<Switch checked={value.recentWeeks === 8} onChange={(_, on) => onChange({ recentWeeks: on ? 8 : 0 })} />}
            label={<><Typography component="span" sx={{ display: "block", fontWeight: 600, fontSize: 15 }}>Also judge the last 8 weeks together</Typography><Typography component="span" sx={{ fontSize: 14, color: "text.secondary" }}>Finds small lasting changes that no single week shows.</Typography></>} />
        </>
      ) : (
        <Box>
          <Typography id="deviations" sx={{ fontWeight: 600, fontSize: 15, mb: 0.5 }}>Width of the band</Typography>
          <ToggleButtonGroup exclusive size="small" aria-labelledby="deviations" value={value.deviations} onChange={(_, v) => v && onChange({ deviations: v })}>
            {([1, 2, 3] as const).map((d) => <ToggleButton key={d} value={d}>{d} {value.rule === "period-band" ? "SD" : "SE"}</ToggleButton>)}
          </ToggleButtonGroup>
        </Box>
      )}
      <Box>
        <Typography id="weeks" sx={{ fontWeight: 600, fontSize: 15, mb: 0.5 }}>One dot covers</Typography>
        <ToggleButtonGroup exclusive size="small" aria-labelledby="weeks" value={value.weeksPerDot} onChange={(_, v) => v && onChange({ weeksPerDot: v })}>
          <ToggleButton value={1}>1 week</ToggleButton><ToggleButton value={2}>2 weeks</ToggleButton><ToggleButton value={4}>4 weeks</ToggleButton>
        </ToggleButtonGroup>
      </Box>
    </Box>
  );
}
