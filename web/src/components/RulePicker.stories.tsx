import type { Meta, StoryObj } from "@storybook/react-vite";
import { useState } from "react";
import type { RuleSettings } from "../api/client";
import { defaults } from "../settings";
import { RulePicker } from "./RulePicker";

const meta = {
  component: RulePicker,
  args: { value: defaults, onChange: () => {} },
  render: function Live({ value }) {
    const [now, set] = useState<RuleSettings>(value);
    return <RulePicker value={now} onChange={(next) => set({ ...now, ...next })} />;
  },
} satisfies Meta<typeof RulePicker>;
export default meta;
type Story = StoryObj<typeof meta>;

export const CountsPatients: Story = {};
export const FixedBand: Story = { args: { value: { ...defaults, rule: "period-band" } } };
