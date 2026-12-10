import { Text, View } from "nsh";
import type { JSX } from "nsh/jsx-runtime";

export function Card(props: { title?: string; subtitle?: string; children?: JSX.Element }) {
  return (
    <View class="gap-3 rounded-2xl border border-border bg-card p-4">
      {props.title ? (
        <View class="gap-1">
          <Text class="text-base font-semibold text-foreground">{props.title}</Text>
          {props.subtitle ? <Text class="text-xs text-muted-foreground">{props.subtitle}</Text> : null}
        </View>
      ) : null}
      {props.children}
    </View>
  );
}
