import { appInfo, openUrl, platform, Text, View } from "nsh";
import { t } from "../i18n";
import { Button } from "../ui/Button";
import { Card } from "../ui/Card";
import { FieldRow } from "../ui/InfoRow";
import { PageHeader } from "../ui/PageHeader";

export function AboutPage() {
  const info = appInfo();

  return (
    <View testID="about-page" class="gap-5">
      <PageHeader title={t("aboutTitle")} subtitle={t("appTagline")} />

      <Card>
        <View class="gap-3">
          <View class="flex-row items-center gap-3">
            <View class="size-11 items-center justify-center rounded-(--radius) bg-primary">
              <Text class="text-base font-semibold text-primary-foreground">D</Text>
            </View>
            <View class="flex-1 gap-0.5">
              <Text class="text-base font-medium tracking-tight text-foreground">DevInfo</Text>
              <Text class="text-xs text-muted-foreground">Native Shell</Text>
            </View>
          </View>
          <Text class="text-sm text-muted-foreground">{t("aboutBody")}</Text>
        </View>
      </Card>

      <Card title={t("build")}>
        <FieldRow label={t("version")} value={info.version ?? "2.0.0-nsh.1"} />
        <FieldRow label={t("build")} value={String(info.build ?? 1)} />
        <FieldRow label={t("framework")} value="Native Shell 0.8.1" />
        <FieldRow label={t("platform")} value={`${platform.os} ${platform.version}`} />
        <FieldRow label={t("license")} value="MIT" />
      </Card>

      <Button
        testID="about-source"
        variant="secondary"
        icon="chevron"
        iconPosition="end"
        label={t("openSource")}
        onPress={() => void openUrl("https://github.com/FIOIU8/DevInfo")}
        class="h-auto w-full justify-between px-4 py-3"
      />
    </View>
  );
}
