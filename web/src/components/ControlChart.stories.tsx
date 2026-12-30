import type { Meta, StoryObj } from "@storybook/react-vite";
import { calm, worse } from "../test/dots";
import { ControlChart } from "./ControlChart";

const meta = {
  component: ControlChart,
  args: { metric: "recall", expected: 0.6, dots: calm, firstDay: "2026-01-05", lastDay: "2026-05-04" },
  argTypes: { onOpen: { action: "open" } },
} satisfies Meta<typeof ControlChart>;
export default meta;
type Story = StoryObj<typeof meta>;

export const Calm: Story = {};
/** All five kinds of dot. The last two are still open and cannot be alarms. */
export const EveryState: Story = { args: { dots: worse, changedOn: "2026-03-09", changeName: "Labs stop arriving" } };
export const NobodyBehindADot: Story = { args: { dots: calm.map((d, i) => (i === 5 ? { ...d, size: 0, hits: 0, value: undefined, low: 0, high: 1 } : d)) } };
export const BeforeTheFirstWeek: Story = { args: { dots: [] } };
export const Narrow: Story = { decorators: [(Story) => <div style={{ width: 280 }}><Story /></div>] };
