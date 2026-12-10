import { Text, View } from "nsh";
import { t } from "../i18n";
import { sections } from "../model/sections";
import {
  countIn,
  ensureSnapshot,
  itemValue,
  itemsIn,
  refreshSnapshot,
  snapshot,
  snapshotError,
  snapshotLoading,
} from "../services/device-store";
import { Card } from "../ui/Card";
import { Icon } from "../ui/Icon";
import { InfoRow } from "../ui/InfoRow";
import { MetricBar } from "../ui/MetricBar";
import { PageHeader } from "../ui/PageHeader";
import { StatusPill } from "../ui/StatusPill";

ensureSnapshot();

/** Android reports `model`; a desktop host reports its own `host` name. */
const headline = () => itemValue("model") ?? itemValue("host") ?? snapshot()?.platform.host ?? t("appName");

const summary = () =>
  [
    itemValue("manufacturer") ?? itemValue("brand"),
    itemValue("device"),
    itemValue("android-version") ?? itemValue("os"),
  ]
    .filter((part): part is string => Boolean(part))
    .join(" · ");

const metrics = () => snapshot()?.metrics ?? [];

const deviceItems = () => itemsIn("device").slice(0, 8);

export function OverviewPage() {
  return (
    <View testID="overview-page" class="gap-4">
      <PageHeader
        title={t("deviceOverview")}
        subtitle={snapshot() ? `${snapshot()?.platform.os} · ${snapshot()?.platform.arch}` : t("loading")}
        trailing={
          <View
            testID="overview-refresh"
            role="button"
            onPress={() => void refreshSnapshot()}
            class="flex-row items-center gap-1.5 rounded-xl border border-border bg-card px-3 py-2"
          >
            <Icon name="refresh" size={15} tone="foreground" />
            <Text class="text-sm text-foreground">{snapshotLoading() ? t("loading") : t("refreshSample")}</Text>
          </View>
        }
      />

      <Card>
        <View class="flex-row items-center gap-3">
          <View class="h-12 w-12 items-center justify-center rounded-2xl bg-primary">
            <Text class="text-lg font-semibold text-primary-foreground">D</Text>
          </View>
          <View class="flex-1 gap-1">
            <Text class="text-xl font-semibold text-foreground">{headline()}</Text>
            <Text class="text-sm text-muted-foreground">{summary() || t("loading")}</Text>
          </View>
          <StatusPill state={snapshot() ? "available" : "unavailable"} />
        </View>
      </Card>

      <View class="flex-row flex-wrap gap-3">
        {metrics().map((metric) => (
          <View style={{ flexBasis: 210, flexGrow: 1 }}>
            <Card>
              <MetricBar label={metric.label} percent={metric.percent} detail={metric.detail} />
            </Card>
          </View>
        ))}
      </View>

      <Card title={t("sectionDevice")} subtitle={t("deviceDetailsNote")}>
        {deviceItems().length > 0 ? (
          deviceItems().map((item) => <InfoRow item={item} />)
        ) : (
          <Text class="text-sm text-muted-foreground">{snapshotError() ?? t("loading")}</Text>
        )}
      </Card>

      <Card title={t("sectionsTitle")} subtitle={t("sectionsNote")}>
        <View class="flex-row flex-wrap gap-2">
          {sections().map((section) => (
            <View class="flex-row items-center gap-2 rounded-lg border border-border px-2.5 py-1">
              <Text class="text-xs text-muted-foreground">{section.label}</Text>
              <Text class="text-xs font-medium text-foreground">{countIn(section.id)}</Text>
            </View>
          ))}
        </View>
      </Card>
    </View>
  );
}
