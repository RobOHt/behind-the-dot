import { createTheme } from "@mui/material/styles";
import type { StayGroup } from "./api/client";

export const ink = {
  line: "#2a62b8",
  band: "#e4ecf8",
  bandEdge: "#b9cdec",
  expected: "#6b7a90",
  grid: "#e6e8ec",
  text: "#1b2533",
  soft: "#566173",
  alarm: "#c62828",
  surface: "#ffffff",
};

/** Checked for colour blindness as a set of three, each also has its own shape. Quiet and open are context. */
export const groupColor: Record<StayGroup, string> = {
  caught: "#00897b",
  missed: "#d4541f",
  false_alarm: "#c79a1c",
  quiet: "#c9ced6",
  open: "#ffffff",
};

export const theme = createTheme({
  palette: {
    primary: { main: "#1f4e96" },
    error: { main: ink.alarm },
    text: { primary: ink.text, secondary: ink.soft },
    background: { default: "#f5f6f8", paper: ink.surface },
    divider: "#dfe3e8",
  },
  shape: { borderRadius: 10 },
  typography: {
    fontFamily: "'Figtree Variable', system-ui, sans-serif",
    h1: { fontSize: "clamp(1.7rem, 1.2rem + 2vw, 2.5rem)", fontWeight: 700, letterSpacing: "-0.02em", lineHeight: 1.15 },
    h2: { fontSize: "1.35rem", fontWeight: 700, letterSpacing: "-0.01em" },
    h3: { fontSize: "1.05rem", fontWeight: 650 },
    button: { textTransform: "none", fontWeight: 600 },
  },
  components: {
    MuiPaper: { defaultProps: { elevation: 0 }, styleOverrides: { root: { border: "1px solid #dfe3e8" } } },
    MuiAppBar: { styleOverrides: { root: { border: 0, borderBottom: "1px solid #dfe3e8" } } },
    MuiToggleButton: { styleOverrides: { root: { paddingBlock: 6, lineHeight: 1.3, color: ink.soft } } },
    // Single buttons with a gap, because a joined row falls apart when it wraps on a phone.
    MuiToggleButtonGroup: {
      styleOverrides: {
        root: {
          flexWrap: "wrap", gap: 6,
          "& .MuiToggleButton-root.MuiToggleButton-root": { margin: 0, borderRadius: 8, border: "1px solid #cfd5dd" },
          "& .MuiToggleButton-root.Mui-selected": { borderColor: "#1f4e96", color: "#1f4e96", backgroundColor: "#e4ecf8" },
        },
      },
    },
    MuiFormLabel: { styleOverrides: { root: { color: ink.text, "&.Mui-focused": { color: ink.text } } } },
    MuiButtonBase: { defaultProps: { disableRipple: true } },
    MuiLink: { defaultProps: { underline: "always" } },
  },
});
