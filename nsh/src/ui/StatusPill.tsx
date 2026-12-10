import { Text, View } from "nsh";
import { t } from "../i18n";
import type { Field } from "../model/types";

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

  return (
    <View class={props.state === "available" ? "rounded-full bg-primary/10 px-2 py-0.5" : "rounded-full bg-muted px-2 py-0.5"}>
      <Text class={props.state === "available" ? "text-xs text-primary" : "text-xs text-muted-foreground"}>{label()}</Text>
    </View>
  );
}
