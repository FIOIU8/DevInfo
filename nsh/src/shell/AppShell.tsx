import { platform, safeArea, Scroll, Text, View, windowSize } from "nsh";
import { t, type MessageKey } from "../i18n";
import { AboutPage } from "../pages/AboutPage";
import { DetailsPage } from "../pages/DetailsPage";
import { LivePage } from "../pages/LivePage";
import { OverviewPage } from "../pages/OverviewPage";
import { SettingsPage } from "../pages/SettingsPage";
import { Icon, type IconName } from "../ui/Icon";
import { route, type Route } from "./route";

interface NavEntry {
  id: Route;
  labelKey: MessageKey;
  icon: IconName;
}

const NAV: NavEntry[] = [
  { id: "overview", labelKey: "overview", icon: "overview" },
  { id: "details", labelKey: "details", icon: "details" },
  { id: "live", labelKey: "live", icon: "live" },
  { id: "settings", labelKey: "settings", icon: "settings" },
  { id: "about", labelKey: "about", icon: "about" },
];

function Brand(props: { compact?: boolean }) {
  return (
    <View class="flex-row items-center gap-2.5">
      <View class="h-9 w-9 items-center justify-center rounded-xl bg-primary">
        <Text class="text-sm font-bold text-primary-foreground">D</Text>
      </View>
      <View class="gap-0.5">
        <Text class="text-base font-semibold text-foreground">DevInfo</Text>
        {props.compact ? null : <Text class="text-xs text-muted-foreground">nsh edition</Text>}
      </View>
    </View>
  );
}

function SidebarItem(props: { entry: NavEntry }) {
  const active = () => route() === props.entry.id;
  return (
    <View
      testID={`nav-${props.entry.id}`}
      role="button"
      onPress={() => route.set(props.entry.id)}
      class={
        active()
          ? "flex-row items-center gap-3 rounded-xl bg-primary/10 px-3 py-2.5"
          : "flex-row items-center gap-3 rounded-xl px-3 py-2.5"
      }
    >
      <Icon name={props.entry.icon} size={18} tone={active() ? "primary" : "muted"} />
      <Text class={active() ? "text-sm font-medium text-primary" : "text-sm text-muted-foreground"}>
        {t(props.entry.labelKey)}
      </Text>
    </View>
  );
}

function TabItem(props: { entry: NavEntry }) {
  const active = () => route() === props.entry.id;
  return (
    <View
      testID={`nav-${props.entry.id}`}
      role="button"
      onPress={() => route.set(props.entry.id)}
      class="flex-1 items-center gap-1 py-1"
    >
      <Icon name={props.entry.icon} size={21} tone={active() ? "primary" : "muted"} />
      <Text class={active() ? "text-xs font-medium text-primary" : "text-xs text-muted-foreground"}>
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

/**
 * Wide layout: a fixed sidebar. It paints its own background from the top edge
 * of the window, so the status bar sits on the sidebar's surface rather than
 * on a separate band.
 */
function WideShell() {
  const insets = safeArea();
  return (
    <View class="flex-1 flex-row bg-background">
      <View
        class="flex-col gap-1 border-r border-border bg-card"
        style={{
          width: 232,
          paddingTop: insets.top + 16,
          paddingBottom: insets.bottom + 16,
          paddingLeft: insets.left + 12,
          paddingRight: 12,
        }}
      >
        <View class="px-1 pb-3">
          <Brand />
        </View>
        {NAV.map((entry) => (
          <SidebarItem entry={entry} />
        ))}
        <View class="flex-1" />
        <Text class="px-2 text-xs text-muted-foreground">
          {platform.os} {platform.version}
        </Text>
      </View>
      <Scroll class="flex-1">
        <View class="gap-5 p-6">{CurrentPage()}</View>
      </Scroll>
    </View>
  );
}

/**
 * Compact layout: a top app bar and a bottom tab bar, both padded by the safe
 * area so the system bars read as part of the app instead of two black bands.
 */
function CompactShell() {
  const insets = safeArea();
  return (
    <View class="flex-1 bg-background">
      <View
        class="border-b border-border bg-card"
        style={{
          paddingTop: insets.top + 10,
          paddingBottom: 10,
          paddingLeft: insets.left + 16,
          paddingRight: insets.right + 16,
        }}
      >
        <View class="flex-row items-center justify-between">
          <Brand compact />
          <Text class="text-xs text-muted-foreground">
            {platform.os} {platform.version}
          </Text>
        </View>
      </View>
      <Scroll class="flex-1">
        <View
          class="gap-4 py-4"
          style={{ paddingLeft: insets.left + 16, paddingRight: insets.right + 16 }}
        >
          {CurrentPage()}
        </View>
      </Scroll>
      <View
        class="flex-row border-t border-border bg-card px-2 pt-2"
        style={{ paddingBottom: insets.bottom + 10 }}
      >
        {NAV.map((entry) => (
          <TabItem entry={entry} />
        ))}
      </View>
    </View>
  );
}

export function AppShell() {
  const wide = () => platform.idiom !== "terminal" && windowSize().width >= 760;
  return (
    <View class="flex-1 bg-background">{wide() ? <WideShell /> : <CompactShell />}</View>
  );
}
