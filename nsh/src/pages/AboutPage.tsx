import { appInfo, openUrl, platform, Text, View } from "nsh";
import { t } from "../i18n";
import { Card } from "../ui/Card";
import { Fact } from "../ui/Fact";
import { Icon } from "../ui/Icon";
import { PageHeader } from "../ui/PageHeader";

export function AboutPage() {
  const info = appInfo();

  return (
    <View testID="about-page" class="gap-4">
      <PageHeader title={t("aboutTitle")} subtitle={t("appTagline")} />

      <Card>
        <View class="flex-row items-center gap-3">
          <View class="h-14 w-14 items-center justify-center rounded-2xl bg-primary">
            <Text class="text-xl font-bold text-primary-foreground">D</Text>
          </View>
          <View class="flex-1 gap-1">
            <Text class="text-xl font-semibold text-foreground">DevInfo</Text>
            <Text class="text-sm text-muted-foreground">Native Shell edition</Text>
          </View>
        </View>
        <Text class="text-sm text-muted-foreground">{t("aboutBody")}</Text>
      </Card>

      <Card title="Build">
        <Fact label={t("version")} value={info.version ?? "2.0.0-nsh.1"} />
        <Fact label={t("build")} value={String(info.build ?? 1)} />
        <Fact label={t("framework")} value="Native Shell (nsh) 0.8.1" />
        <Fact label={t("platform")} value={`${platform.os} ${platform.version}`} />
        <Fact label={t("license")} value="MIT" />
      </Card>

      <View
        testID="about-source"
        role="button"
        onPress={() => void openUrl("https://github.com/FIOIU8/DevInfo")}
        class="flex-row items-center justify-between rounded-2xl border border-border bg-card p-4"
      >
        <Text class="text-sm text-foreground">{t("openSource")}</Text>
        <Icon name="chevron" size={16} tone="muted" />
      </View>
    </View>
  );
}
