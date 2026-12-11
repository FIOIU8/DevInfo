import { expect, open, test } from "nsh/test";

test("shows the overview", async () => {
  const app = await open("./App.tsx");
  expect(app.texts()).toContain("DevInfo");
  expect(app.texts()).toContain("Device overview");
});

test("navigates between pages", async () => {
  const app = await open("./App.tsx");
  await app.press("id:nav-details");
  expect(app.shows("id:details-page")).toBe(true);
  await app.press("id:nav-live");
  expect(app.shows("id:live-page")).toBe(true);
  await app.press("id:nav-overview");
  expect(app.shows("id:overview-page")).toBe(true);
});

test("filters detail sections", async () => {
  const app = await open("./App.tsx");
  await app.press("id:nav-details");
  await app.waitFor("text:Host name");
  await app.press("id:section-power");
  expect(app.texts()).toContain("Battery");
  expect(app.texts()).not.toContain("Host name");
});

test("switches language from settings", async () => {
  const app = await open("./App.tsx");
  await app.press("id:nav-settings");
  await app.press("id:language-zh");
  expect(app.texts()).toContain("设置");
});

test("reads the host collector", async () => {
  const app = await open("./App.tsx");
  await app.waitFor("text:Host name");
  expect(app.texts()).toContain("Operating system");
});

test("renders at a desktop viewport", async () => {
  const app = await open("./App.tsx", { width: 1200, height: 800, platform: "windows" });
  expect(app.shows("id:nav-overview")).toBe(true);
  expect(app.texts()).toContain("Device overview");
});

test("reads saved settings", async () => {
  const app = await open("./App.tsx", { storage: { "settings.language": "zh" } });
  await app.waitFor("text:设置");
});

test("writes changed settings", async () => {
  const app = await open("./App.tsx");
  await app.press("id:nav-settings");
  await app.press("id:appearance-dark");
  await app.waitUntil(() => (app.storage() as Record<string, string>)["settings.appearance"] === "dark");
});

test("searches detail fields", async () => {
  const app = await open("./App.tsx");
  await app.press("id:nav-details");
  await app.waitFor("text:Host name");
  await app.type("id:details-search", "host");
  expect(app.texts()).toContain("Host name");
  expect(app.texts()).not.toContain("Battery");
});

test("copies the visible details as JSON", async () => {
  const app = await open("./App.tsx");
  await app.press("id:nav-details");
  await app.waitFor("text:Host name");
  await app.press("id:copy-details");
  await app.waitUntil(() => app.clipboard()?.includes("host") ?? false);
});

test("samples live metrics from the collector", async () => {
  const app = await open("./App.tsx");
  await app.press("id:nav-live");
  await app.waitFor("text:Overall");
  expect(app.texts()).not.toContain("37%");
});

/**
 * The accessibility tree, searched by role and name. Walking it keeps the test
 * independent of the selector grammar: what matters here is the semantics the
 * interface publishes, not how a step happens to address a node.
 */
function node(app: { accessibility: (selector?: string | null) => unknown }, role: string, name: string) {
  const walk = (current: unknown): Record<string, unknown> | null => {
    if (!current) return null;
    const entry = current as Record<string, unknown>;
    if (entry.role === role && entry.name === name) return entry;
    for (const child of (entry.children as unknown[]) ?? []) {
      const found = walk(child);
      if (found) return found;
    }
    return null;
  };
  return walk(app.accessibility()) as
    | { selected?: boolean; checked?: string | null; level?: number | null; disabled?: boolean; children: unknown[] }
    | null;
}

test("exposes the page structure as a heading and a tab list", async () => {
  const app = await open("./App.tsx", { width: 1200, height: 800, platform: "windows" });
  await app.press("id:nav-details");
  await app.waitFor("text:Host name");

  expect(node(app, "header", "Device details")?.level).toBe(1);

  const sections = node(app, "tablist", "Sections");
  expect(sections?.children.length).toBe(9);
  const first = sections?.children[0] as { role?: string; selected?: boolean };
  expect(first.role).toBe("tab");
  expect(first.selected).toBe(true);
});

test("reports a switch with its label and value", async () => {
  const app = await open("./App.tsx");
  await app.press("id:nav-settings");

  const masking = node(app, "switch", "Mask identifiers");
  expect(masking?.checked).toBe("true");
  expect(masking?.disabled).toBe(false);
});
