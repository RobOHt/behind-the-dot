import AppBar from "@mui/material/AppBar";
import Box from "@mui/material/Box";
import Container from "@mui/material/Container";
import Link from "@mui/material/Link";
import Toolbar from "@mui/material/Toolbar";
import { lazy, Suspense, useEffect, type MouseEvent } from "react";
import { Alerts } from "./pages/Alerts";
import { Charts } from "./pages/Charts";
import { address, useSettings, type Page } from "./settings";

const Findings = lazy(() => import("./pages/Findings").then((m) => ({ default: m.Findings })));
const pages: { page: Page; name: string }[] = [
  { page: "charts", name: "Charts" },
  { page: "alerts", name: "Try an alert" },
  { page: "findings", name: "What came out" },
];

export function App() {
  const [settings, change] = useSettings();
  const current = pages.find((p) => p.page === settings.page)!;
  useEffect(() => { document.title = `${current.name} · Behind the Dot`; }, [current]);
  const go = (page: Page) => (e: MouseEvent) => {
    if (e.metaKey || e.ctrlKey || e.shiftKey || e.button !== 0) return;
    e.preventDefault();
    change({ page });
  };
  return (
    <>
      <AppBar position="static" color="inherit" elevation={0}>
        <Container maxWidth="xl">
          <Toolbar disableGutters sx={{ gap: { xs: 1.5, sm: 3 }, flexWrap: "wrap", py: 0.5 }}>
            <Link href="/" onClick={go("charts")} underline="none" color="text.primary" sx={{ display: "flex", alignItems: "center", gap: 1, fontWeight: 700, fontSize: 18 }}>
              <img src="/icon.svg" alt="" width={26} height={26} />Behind the Dot
            </Link>
            <Box component="nav" aria-label="Pages" sx={{ display: "flex", gap: { xs: 1.5, sm: 2.5 } }}>
              {pages.map((p) => (
                <Link key={p.page} href={address({ ...settings, page: p.page })} onClick={go(p.page)} aria-current={p.page === settings.page ? "page" : undefined}
                  underline="none" color={p.page === settings.page ? "primary" : "text.secondary"} sx={{ py: 1, fontWeight: 600, borderBottom: "2px solid", borderColor: p.page === settings.page ? "primary.main" : "transparent" }}>
                  {p.name}
                </Link>
              ))}
            </Box>
            <Link href="https://github.com/RobOHt/behind-the-dot" sx={{ ml: { sm: "auto" }, fontWeight: 600 }}>Code</Link>
          </Toolbar>
        </Container>
      </AppBar>
      <Container component="main" maxWidth="xl" sx={{ py: { xs: 3, md: 4 } }}>
        {settings.page === "charts" && <Charts settings={settings} change={change} />}
        {settings.page === "alerts" && <Alerts settings={settings} change={change} />}
        {settings.page === "findings" && <Suspense><Findings change={change} /></Suspense>}
      </Container>
      <Container component="footer" maxWidth="xl" sx={{ pb: 4, fontSize: 14, color: "text.secondary" }}>
        Built by <Link href="https://github.com/RobOHt">Robin Zhong</Link>. The ICU stays are real and anonymous, from the{" "}
        <Link href="https://physionet.org/content/challenge-2019/1.0.0/">PhysioNet Challenge 2019</Link> (CC BY 4.0). The
        calendar and the model are mine. Not for clinical use.
      </Container>
    </>
  );
}
