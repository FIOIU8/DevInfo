import { Clipboard, signal, Text, View } from "nsh";
import { Input } from "nsh/base";
import { t } from "../i18n";
import { sections } from "../model/sections";
import type { SectionId } from "../model/types";
import { ensureSnapshot, itemsIn, snapshotError, snapshotLoading } from "../services/device-store";
import { redactedItem } from "../services/privacy";
import { Button } from "../ui/Button";
import { Card } from "../ui/Card";
import { Empty } from "../ui/Empty";
import { Icon } from "../ui/Icon";
import { InfoRow } from "../ui/InfoRow";
import { PageHeader } from "../ui/PageHeader";
import { Segmented } from "../ui/Segmented";

const activeSection = signal<SectionId | "all">("all");
const query = signal("");
const copied = signal(false);

ensureSnapshot();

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
  const sectionOptions = () => [
    { id: "all", label: t("allSections") },
    ...sections().map((section) => ({ id: section.id, label: section.label })),
  ];

  return (
    <View testID="details-page" class="gap-5">
      <PageHeader
        title={t("deviceDetails")}
        subtitle={t("deviceDetailsNote")}
        trailing={
          <Button
            testID="copy-details"
            icon={copied() ? "check" : "copy"}
            label={copied() ? t("copied") : t("copyJson")}
            onPress={copy}
          />
        }
      />

      <View class="h-9 flex-row items-center gap-2 rounded-(--radius) border border-border bg-card px-2.5 focus-within:border-ring focus-within:ring-2 focus-within:ring-ring/20">
        <Icon name="search" size={15} tone="muted" />
        <Input
          testID="details-search"
          class="h-full flex-1 text-sm text-foreground placeholder:text-muted-foreground"
          value={query()}
          placeholder={t("searchFields")}
          onChange={(event) => query.set(event.value)}
        />
      </View>

      <Segmented
        wrap
        testIDPrefix="section"
        accessibilityLabel={t("sectionsTitle")}
        selected={activeSection()}
        onSelect={(id) => activeSection.set(id as SectionId | "all")}
        options={sectionOptions()}
      />

      <Card>
        {visible().length > 0 ? (
          visible().map((item) => <InfoRow item={item} />)
        ) : (
          <Empty
            message={snapshotLoading() ? t("loading") : (snapshotError() ?? t("emptySection"))}
            tone={snapshotError() ? "danger" : "muted"}
            busy={snapshotLoading()}
          />
        )}
      </Card>
    </View>
  );
}
