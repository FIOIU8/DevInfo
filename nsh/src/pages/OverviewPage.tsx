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
import { Button } from "../ui/Button";
import { Card } from "../ui/Card";
import { Empty } from "../ui/Empty";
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
    <View testID="overview-page" class="gap-5">
      <PageHeader
        title={t("deviceOverview")}
        subtitle={snapshot() ? `${snapshot()?.platform.os} · ${snapshot()?.platform.arch}` : t("loading")}
        trailing={
          <Button
            testID="overview-refresh"
            icon="refresh"
            label={t("refreshSample")}
            busy={snapshotLoading()}
            onPress={() => void refreshSnapshot()}
          />
        }
      />

      <Card>
        <View class="flex-row items-center gap-3">
          <View class="size-10 items-center justify-center rounded-(--radius) bg-primary">
            <Text class="text-sm font-semibold text-primary-foreground">D</Text>
          </View>
          <View class="flex-1 gap-0.5">
            <Text class="text-base font-medium tracking-tight text-foreground">{headline()}</Text>
            <Text class="text-xs text-muted-foreground">{summary() || t("loading")}</Text>
          </View>
          <StatusPill state={snapshot() ? "available" : "unavailable"} />
        </View>
      </Card>

      <Card>
        {metrics().length > 0 ? (
          metrics().map((metric) => (
            <View class="border-b border-border py-2.5 last:border-b-0">
              <MetricBar label={metric.label} percent={metric.percent} detail={metric.detail} />
            </View>
          ))
        ) : (
          <Empty
            message={snapshotError() ?? t("loading")}
            tone={snapshotError() ? "danger" : "muted"}
            busy={snapshotLoading()}
          />
        )}
      </Card>

      <Card title={t("sectionDevice")} subtitle={t("deviceDetailsNote")}>
        {deviceItems().length > 0 ? (
          deviceItems().map((item) => <InfoRow item={item} />)
        ) : (
          <Empty
            message={snapshotError() ?? t("loading")}
            tone={snapshotError() ? "danger" : "muted"}
            busy={snapshotLoading()}
          />
        )}
      </Card>

      <Card title={t("sectionsTitle")} subtitle={t("sectionsNote")}>
        {sections().map((section) => (
          <View class="flex-row items-center justify-between gap-3 border-b border-border py-2 last:border-b-0">
            <Text class="text-sm text-muted-foreground">{section.label}</Text>
            <Text class="text-sm tabular-nums text-foreground">{countIn(section.id)}</Text>
          </View>
        ))}
      </Card>
    </View>
  );
}
