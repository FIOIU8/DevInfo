import { Clipboard, signal, Text, View } from "nsh";
import { Input } from "nsh/base";
import { t } from "../i18n";
import { sections } from "../model/sections";
import type { SectionId } from "../model/types";
import { ensureSnapshot, itemsIn, snapshotError, snapshotLoading } from "../services/device-store";
import { redactedItem } from "../services/privacy";
import { Card } from "../ui/Card";
import { Icon } from "../ui/Icon";
import { InfoRow } from "../ui/InfoRow";
import { PageHeader } from "../ui/PageHeader";

const activeSection = signal<SectionId | "all">("all");
const query = signal("");
const copied = signal(false);

ensureSnapshot();

function SectionTab(props: { id: SectionId | "all"; label: string }) {
  const active = () => activeSection() === props.id;
  return (
    <View
      testID={`section-${props.id}`}
      role="button"
      onPress={() => activeSection.set(props.id)}
      class={
        active()
          ? "rounded-lg border border-border bg-card px-2.5 py-1"
          : "rounded-lg border border-transparent px-2.5 py-1"
      }
    >
      <Text class={active() ? "text-xs font-medium text-foreground" : "text-xs text-muted-foreground"}>{props.label}</Text>
    </View>
  );
}

export function DetailsPage() {
  const visible = () => {
    const needle = query().trim().toLowerCase();
    return itemsIn(activeSection()).filter((item) => !needle || item.label.toLowerCase().includes(needle));
  };
  const copy = () => {
    // Identifiers stay masked in the clipboard even when revealed on screen.
    void Clipboard.writeText(JSON.stringify(visible().map(redactedItem))).then(() => {
      copied.set(true);
      setTimeout(() => copied.set(false), 1500);
    });
  };

  return (
    <View testID="details-page" class="gap-4">
      <PageHeader
        title={t("deviceDetails")}
        subtitle={t("deviceDetailsNote")}
        trailing={
          <View
            testID="copy-details"
            role="button"
            onPress={copy}
            class="flex-row items-center gap-1.5 rounded-xl border border-border bg-card px-3 py-2"
          >
            <Icon name={copied() ? "check" : "copy"} size={15} tone={copied() ? "primary" : "foreground"} />
            <Text class="text-sm text-foreground">{copied() ? t("copied") : t("copyJson")}</Text>
          </View>
        }
      />

      <View class="flex-row flex-wrap gap-1 rounded-xl bg-muted p-1.5">
        <SectionTab id="all" label={t("allSections")} />
        {sections().map((section) => (
          <SectionTab id={section.id} label={section.label} />
        ))}
      </View>

      <View class="flex-row items-center gap-2 rounded-xl border border-border bg-card px-3 py-2.5">
        <Icon name="search" size={16} tone="muted" />
        <Input
          testID="details-search"
          class="flex-1"
          value={query()}
          placeholder={t("searchFields")}
          onChange={(event) => query.set(event.value)}
        />
      </View>

      <Card>
        {visible().length > 0 ? (
          visible().map((item) => <InfoRow item={item} />)
        ) : (
          <Text class="text-sm text-muted-foreground">
            {snapshotLoading() ? t("loading") : (snapshotError() ?? t("emptySection"))}
          </Text>
        )}
      </Card>
    </View>
  );
}
