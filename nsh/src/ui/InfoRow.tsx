import { Text, View } from "nsh";
import type { JSX } from "nsh/jsx-runtime";
import { t } from "../i18n";
import { fieldText, type InfoItem } from "../model/types";
import { displayedValue, isRevealed, toggleRevealed } from "../services/privacy";
import { Button } from "./Button";

export type RowTone = "default" | "muted" | "danger";

/**
 * A label and a value on one line, separated from the next row by a hairline.
 * Rows are the only place that draws a separator, and the last one never does,
 * so a list ends flush with its card instead of trailing a stray rule.
 */
export function FieldRow(props: {
  label: string;
  value: string;
  tone?: RowTone;
  mono?: boolean;
  trailing?: JSX.Element;
}) {
  const tone = () => props.tone ?? "default";
  const valueClass = () => {
    const base = "flex-1 text-right text-sm";
    if (tone() === "danger") return `${base} text-destructive`;
    if (tone() === "muted") return `${base} text-muted-foreground`;
    return `${base} text-foreground`;
  };

  return (
    <View class="flex-row items-start justify-between gap-4 border-b border-border py-2.5 last:border-b-0">
      <Text class="shrink-0 text-sm text-muted-foreground">{props.label}</Text>
      <View class="flex-1 flex-row items-start justify-end gap-2">
        <Text class={`${valueClass()}${props.mono ? " font-mono" : " tabular-nums"}`}>{props.value}</Text>
        {props.trailing ? props.trailing : null}
      </View>
    </View>
  );
}

/**
 * A field row that knows which values identify the device. Identifiers render
 * masked and carry their own reveal control, so a page never has to decide
 * that itself.
 */
export function InfoRow(props: { item: InfoItem }) {
  const value = () => displayedValue(props.item);
  const available = () => value().state === "available";
  const canReveal = () => props.item.sensitive === true && props.item.value.state === "available";

  return (
    <FieldRow
      label={props.item.label}
      value={fieldText(value())}
      tone={available() ? "default" : "muted"}
      mono={canReveal() && available()}
      trailing={
        canReveal() ? (
          <Button
            testID={`reveal-${props.item.id}`}
            size="sm"
            variant="ghost"
            label={isRevealed(props.item.id) ? t("hide") : t("show")}
            onPress={() => toggleRevealed(props.item.id)}
            class="shrink-0"
          />
        ) : undefined
      }
    />
  );
}
