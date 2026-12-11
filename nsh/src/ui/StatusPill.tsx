import { Text, View } from "nsh";
import { t } from "../i18n";
import type { Field } from "../model/types";

/**
 * A device field's state as a dot and a word. The dot carries the colour and
 * the word carries the meaning, so the state is readable without relying on
 * colour alone.
 */
export function StatusPill(props: { state: Field<unknown>["state"] }) {
  const label = () => {
    switch (props.state) {
      case "available":
        return t("available");
      case "denied":
        return t("denied");
      case "unsupported":
        return t("unsupported");
      default:
        return t("unavailable");
    }
  };

  const dot = () => {
    switch (props.state) {
      case "available":
        return "bg-primary";
      case "denied":
        return "bg-destructive";
      default:
        return "bg-muted-foreground";
    }
  };

  return (
    <View class="flex-row items-center gap-1.5">
      <View class={`size-1.5 rounded-full ${dot()}`} />
      <Text class="text-xs text-muted-foreground">{label()}</Text>
    </View>
  );
}
