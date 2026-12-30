import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { calm, worse } from "../test/dots";
import { ControlChart, countAlarms } from "./ControlChart";

const props = { metric: "recall", expected: 0.6, firstDay: "2026-01-05", lastDay: "2026-06-01" } as const;

describe("ControlChart", () => {
  it("gives every state its own shape", () => {
    const { container } = render(<ControlChart {...props} dots={worse} />);
    const marks = [...container.querySelectorAll("[data-mark]")].map((m) => m.getAttribute("data-mark"));
    expect(marks.filter((m) => m === "alarm")).toHaveLength(1);
    expect(marks.filter((m) => m === "trend")).toHaveLength(1);
    expect(marks.filter((m) => m === "open")).toHaveLength(2);
    expect(marks).toHaveLength(worse.length);
    expect(countAlarms(worse)).toBe(2);
  });

  it("can be read and opened from the keyboard", async () => {
    const open = vi.fn();
    render(<ControlChart {...props} dots={worse} onOpen={open} />);
    screen.getByRole("application").focus();
    await userEvent.keyboard("{Home}");
    expect(screen.getByRole("status")).toHaveTextContent("Jan 5 to Jan 11");
    await userEvent.keyboard("{ArrowLeft}{ArrowRight}{ArrowRight}");
    expect(screen.getByRole("status")).toHaveTextContent("Jan 19 to Jan 25");
    await userEvent.keyboard("{Enter}");
    expect(open).toHaveBeenLastCalledWith(2);
    await userEvent.keyboard("{End}{ArrowRight}");
    expect(screen.getByRole("status")).toHaveTextContent("31 of 60 patients is still open");
  });

  it("draws an empty chart before the first week", () => {
    render(<ControlChart {...props} dots={[]} />);
    expect(screen.getByRole("application")).toHaveAccessibleName(/0 dots/);
  });

  it("leaves a gap where nobody was behind the dot", () => {
    const dots = calm.map((d, i) => (i === 5 ? { ...d, size: 0, hits: 0, value: undefined } : d));
    const { container } = render(<ControlChart {...props} dots={dots} />);
    expect(container.querySelectorAll("polyline")).toHaveLength(2);
  });
});
