import { platform, safeArea, Scroll, Text, View, windowSize } from "nsh";
import { Tab, Tabs } from "nsh/base";
import { t, type MessageKey } from "../i18n";
import { AboutPage } from "../pages/AboutPage";
import { DetailsPage } from "../pages/DetailsPage";
import { LivePage } from "../pages/LivePage";
import { OverviewPage } from "../pages/OverviewPage";
import { SettingsPage } from "../pages/SettingsPage";
import { Button } from "../ui/Button";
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

/** The mark and the wordmark. Nothing else belongs in the chrome's identity. */
function Brand() {
  return (
    <View class="flex-row items-center gap-2">
      <View class="size-7 items-center justify-center rounded-(--radius) bg-primary">
        <Text class="text-xs font-semibold text-primary-foreground">D</Text>
      </View>
      <Text class="text-sm font-medium tracking-tight text-foreground">DevInfo</Text>
    </View>
  );
}

/** Where the collector is running: the one fact the chrome keeps on screen. */
function Host() {
  return (
    <View class="gap-0.5">
      <Text class="text-xs text-muted-foreground">
        {platform.os} {platform.version}
      </Text>
      <Text class="text-xs text-muted-foreground">{platform.idiom}</Text>
    </View>
  );
}

/**
 * A page in the sidebar. It is the same press target as every other button, so
 * hover, press and the keyboard ring match, and `selected` carries the current
 * page for the eye and for screen readers.
 */
function SidebarItem(props: { entry: NavEntry }) {
  const active = () => route() === props.entry.id;
  return (
    <Button
      testID={`nav-${props.entry.id}`}
      variant="ghost"
      selected={active()}
      icon={props.entry.icon}
      label={t(props.entry.labelKey)}
      onPress={() => route.set(props.entry.id)}
      class="h-8 justify-start px-2"
    />
  );
}

/**
 * A page in the bottom bar. The tab list draws the indicator over the current
 * tab, so the bar shows where you are without the labels changing weight.
 */
function TabItem(props: { entry: NavEntry }) {
  const active = () => route() === props.entry.id;
  return (
    <Tab
      testID={`nav-${props.entry.id}`}
      selected={active()}
      onPress={() => route.set(props.entry.id)}
      class="flex-1 items-center gap-1 py-2"
    >
      <Icon name={props.entry.icon} size={20} tone={active() ? "primary" : "muted"} />
      <Text class={active() ? "text-xs font-medium text-primary" : "text-xs text-muted-foreground"}>
        {t(props.entry.labelKey)}
      </Text>
    </Tab>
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
 * Wide layout: a fixed sidebar on the window's own background, and one readable
 * column of content beside it. The sidebar paints from the top edge of the
 * window, so the status bar sits on the sidebar's surface rather than on a
 * separate band.
 */
function WideShell() {
  const insets = safeArea();
  return (
    <View class="flex-1 flex-row bg-background">
      <View
        class="flex-col border-r border-border"
        style={{
          width: 232,
          paddingTop: insets.top + 12,
          paddingBottom: insets.bottom + 12,
          paddingLeft: insets.left + 10,
          paddingRight: 10,
        }}
      >
        <View class="px-2 pb-4">
          <Brand />
        </View>
        <View class="gap-0.5">
          {NAV.map((entry) => (
            <SidebarItem entry={entry} />
          ))}
        </View>
        <View class="flex-1" />
        <View class="border-t border-border px-2 pt-3">
          <Host />
        </View>
      </View>
      <Scroll class="flex-1">
        <View class="mx-auto w-full max-w-4xl gap-5 px-8 py-7">{CurrentPage()}</View>
      </Scroll>
    </View>
  );
}

/**
 * Compact layout: a quiet app bar and a bottom tab bar, both padded by the safe
 * area so the system bars read as part of the app instead of two black bands.
 */
function CompactShell() {
  const insets = safeArea();
  return (
    <View class="flex-1 bg-background">
      <View
        class="border-b border-border"
        style={{
          paddingTop: insets.top + 8,
          paddingBottom: 8,
          paddingLeft: insets.left + 16,
          paddingRight: insets.right + 16,
        }}
      >
        <View class="h-7 flex-row items-center justify-between">
          <Brand />
          <Text class="text-xs text-muted-foreground">
            {platform.os} {platform.version}
          </Text>
        </View>
      </View>
      <Scroll class="flex-1">
        <View
          class="gap-5 py-5"
          style={{ paddingLeft: insets.left + 16, paddingRight: insets.right + 16 }}
        >
          {CurrentPage()}
        </View>
      </Scroll>
      <View class="border-t border-border" style={{ paddingBottom: insets.bottom + 4 }}>
        <Tabs class="flex-row">
          {NAV.map((entry) => (
            <TabItem entry={entry} />
          ))}
        </Tabs>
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
