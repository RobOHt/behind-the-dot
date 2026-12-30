import type { Meta, StoryObj } from "@storybook/react-vite";
import type { Stay, StayGroup } from "../api/client";
import { PatientGrid } from "./PatientGrid";

const of = (group: StayGroup, n: number): Stay[] =>
  Array.from({ length: n }, (_, i) => ({ id: i + 1, admittedAt: "2026-01-05T00:00:00Z", hours: 30, peak: 0.02, flagged: false, group }));
const meta = {
  component: PatientGrid,
  args: { stays: [...of("caught", 8), ...of("missed", 6), ...of("false_alarm", 21), ...of("quiet", 119), ...of("open", 6)], groups: ["caught", "missed"] },
} satisfies Meta<typeof PatientGrid>;
export default meta;
type Story = StoryObj<typeof meta>;

export const Recall: Story = {};
export const Precision: Story = { args: { groups: ["caught", "false_alarm"] } };
