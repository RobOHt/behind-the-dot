import Box from "@mui/material/Box";
import type { Stay, StayGroup } from "../api/client";
import { groupColor, ink } from "../theme";
import { groupWords } from "../words";

const order: StayGroup[] = ["caught", "missed", "false_alarm", "open", "quiet"];

/** One mark for each patient, sorted by what became of them. */
export function PatientGrid({ stays, groups }: { stays: Stay[]; groups: StayGroup[] }) {
  return (
    <Box component="ul" sx={{ listStyle: "none", p: 0, m: 0, display: "grid", gap: 1.25 }}>
      {order.map((group) => {
        const n = stays.filter((s) => s.group === group).length;
        if (!n) return null;
        const counts = groups.includes(group);
        const flagged = group === "open" ? stays.filter((s) => s.group === "open" && s.flagged).length : 0;
        return (
          <Box component="li" key={group} sx={{ opacity: counts ? 1 : 0.55 }}>
            <Box sx={{ fontSize: 14, mb: 0.25 }}>
              <b>{n}</b> {groupWords[group].name.toLowerCase()} <Box component="span" sx={{ color: "text.secondary" }}>({groupWords[group].about}{flagged ? `, ${flagged} flagged so far` : ""}{counts ? "" : ", not part of this dot"})</Box>
            </Box>
            <Box aria-hidden sx={{ display: "flex", flexWrap: "wrap", gap: "3px" }}>
              {Array.from({ length: n }, (_, i) => <GroupMark key={i} group={group} />)}
            </Box>
          </Box>
        );
      })}
    </Box>
  );
}

export function GroupMark({ group, size = 12 }: { group: StayGroup; size?: number }) {
  const fill = groupColor[group];
  return (
    <svg width={size} height={size} viewBox="0 0 12 12" aria-hidden>
      {group === "missed" ? <path d="M6 .5 11.5 6 6 11.5.5 6Z" fill={fill} />
        : group === "false_alarm" ? <path d="M6 1 11.5 11H.5Z" fill={fill} />
        : group === "open" ? <circle cx={6} cy={6} r={4.6} fill="#fff" stroke={ink.soft} strokeDasharray="2 1.5" />
        : <circle cx={6} cy={6} r={group === "quiet" ? 3.6 : 5.2} fill={fill} />}
    </svg>
  );
}
