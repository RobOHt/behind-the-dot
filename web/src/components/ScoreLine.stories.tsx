import type { Meta, StoryObj } from "@storybook/react-vite";
import { ScoreLine } from "./ScoreLine";

const line = (from: number, values: number[]) => values.map((score, i) => ({ hour: from + i, score }));
const meta = { component: ScoreLine, args: { threshold: 0.06, scores: line(1, [0.01, 0.012, 0.02, 0.03, 0.05, 0.08, 0.12, 0.1, 0.16, 0.3]) } } satisfies Meta<typeof ScoreLine>;
export default meta;
type Story = StoryObj<typeof meta>;

export const Caught: Story = { args: { flaggedAtHour: 6, onsetHour: 9 } };
export const Missed: Story = { args: { scores: line(1, [0.004, 0.006, 0.008, 0.02, 0.018, 0.03]), onsetHour: 7 } };
/** A third of the recordings begin later in the stay. */
export const RecordedLate: Story = { args: { scores: line(14, [0.02, 0.03, 0.07, 0.05]), flaggedAtHour: 16 } };
