import "@fontsource-variable/figtree";
import CssBaseline from "@mui/material/CssBaseline";
import { ThemeProvider } from "@mui/material/styles";
import type { Preview } from "@storybook/react-vite";
import { theme } from "../src/theme";

const preview: Preview = {
  decorators: [(Story) => <ThemeProvider theme={theme}><CssBaseline /><div style={{ maxWidth: 620, padding: 16, background: "#fff" }}><Story /></div></ThemeProvider>],
  parameters: { a11y: { test: "error" } },
};
export default preview;
