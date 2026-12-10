import { platform, Scroll, Text, View, windowSize } from "nsh";
import { t, type MessageKey } from "../i18n";
import { AboutPage } from "../pages/AboutPage";
import { DetailsPage } from "../pages/DetailsPage";
import { LivePage } from "../pages/LivePage";
import { OverviewPage } from "../pages/OverviewPage";
import { SettingsPage } from "../pages/SettingsPage";
import { route, type Route } from "./route";

interface NavEntry {
  id: Route;
  labelKey: MessageKey;
  glyph: string;
}

const NAV: NavEntry[] = [
  { id: "overview", labelKey: "overview", glyph: "▣" },
  { id: "details", labelKey: "details", glyph: "▤" },
  { id: "live", labelKey: "live", glyph: "◉" },
  { id: "settings", labelKey: "settings", glyph: "⚙" },
  { id: "about", labelKey: "about", glyph: "ⓘ" },
];


function Brand(props: { compact?: boolean }) {
  return (
    <View class="flex-row items-center gap-2 px-1">
      <View class="h-8 w-8 items-center justify-center rounded-lg bg-primary">
        <Text class="text-sm font-bold text-primary-foreground">D</Text>
      </View>
      <View class="gap-0.5">
        <Text class="text-base font-semibold text-foreground">DevInfo</Text>
        {props.compact ? null : <Text class="text-xs text-muted-foreground">nsh edition</Text>}
      </View>
    </View>
  );
}

function NavButton(props: { entry: NavEntry }) {
  const active = () => route() === props.entry.id;
  return (
    <View
      testID={`nav-${props.entry.id}`}
      role="button"
      onPress={() => route.set(props.entry.id)}
      class={
        active()
          ? "flex-row items-center gap-2 rounded-lg bg-primary px-3 py-2"
          : "flex-row items-center gap-2 rounded-lg px-3 py-2"
      }
    >
      <Text class={active() ? "text-primary-foreground" : "text-muted-foreground"}>{props.entry.glyph}</Text>
      <Text class={active() ? "text-sm font-medium text-primary-foreground" : "text-sm text-muted-foreground"}>
        {t(props.entry.labelKey)}
      </Text>
    </View>
  );
}

function CurrentPage() {
  switch (route()) {
    case "details":
      return <DetailsPage />;
    case "live":
      return <LivePage />;
    case "settings":
      return <SettingsPage />;
    case "about":
      return <AboutPage />;
    default:
      return <OverviewPage />;
  }
}

function DesktopShell() {
  return (
    <View class="flex-1 flex-row">
      <View class="flex-col gap-1 border-r border-border bg-card p-3" style={{ width: 224 }}>
        <Brand />
        <View class="h-2" />
        {NAV.map((entry) => (
          <NavButton entry={entry} />
        ))}
        <View class="flex-1" />
        <Text class="px-1 text-xs text-muted-foreground">
          {platform.os} · {platform.version}
        </Text>
      </View>
      <Scroll class="flex-1">
        <View class="gap-4 p-4">{CurrentPage()}</View>
      </Scroll>
    </View>
  );
}

function CompactShell() {
  return (
    <View class="flex-1 flex-col">
      <View class="gap-2 border-b border-border bg-card px-3 py-2">
        <View class="flex-row items-center justify-between">
          <Brand compact />
          <Text class="text-xs text-muted-foreground">
            {platform.os} · {platform.version}
          </Text>
        </View>
        <View class="flex-row flex-wrap gap-1">
          {NAV.map((entry) => (
            <NavButton entry={entry} />
          ))}
        </View>
      </View>
      <Scroll class="flex-1">
        <View class="gap-4 p-3">{CurrentPage()}</View>
      </Scroll>
    </View>
  );
}

export function AppShell() {
  const wide = () => platform.idiom !== "terminal" && windowSize().width >= 760;
  return (
    <View class="flex-1 bg-background pt-[env(safe-area-inset-top)] pr-[env(safe-area-inset-right)] pb-[env(safe-area-inset-bottom)] pl-[env(safe-area-inset-left)]">
      {wide() ? <DesktopShell /> : <CompactShell />}
    </View>
  );
}
