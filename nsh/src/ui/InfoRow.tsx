import { Text, View } from "nsh";
import { t } from "../i18n";
import { fieldText, type InfoItem } from "../model/types";
import { displayedValue, isRevealed, toggleRevealed } from "../services/privacy";

/**
 * A single field row. Sensitive values render masked and carry their own
 * reveal control, so the page itself never has to know which fields are
 * identifiers.
 */
export function InfoRow(props: { item: InfoItem }) {
  const value = () => displayedValue(props.item);
  const isAvailable = () => value().state === "available";
  const canReveal = () => props.item.sensitive === true && props.item.value.state === "available";

  return (
    <View class="flex-row items-start justify-between gap-3 border-b border-border py-2.5">
      <View class="flex-row items-center gap-2">
        <View class={isAvailable() ? "h-2 w-2 rounded-full bg-primary" : "h-2 w-2 rounded-full bg-muted-foreground"} />
        <Text class="text-sm text-muted-foreground">{props.item.label}</Text>
      </View>
      <View class="items-end gap-1">
        <Text class={isAvailable() ? "text-right text-sm text-foreground" : "text-right text-sm text-muted-foreground"}>
          {fieldText(value())}
        </Text>
        {canReveal() ? (
          <View
            testID={`reveal-${props.item.id}`}
            role="button"
            onPress={() => toggleRevealed(props.item.id)}
            class="rounded-md px-1.5 py-0.5"
          >
            <Text class="text-xs text-muted-foreground">{isRevealed(props.item.id) ? t("hide") : t("show")}</Text>
          </View>
        ) : null}
      </View>
    </View>
  );
}
