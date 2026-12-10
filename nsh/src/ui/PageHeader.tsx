import { Text, View } from "nsh";
import type { JSX } from "nsh/jsx-runtime";

export function PageHeader(props: { title: string; subtitle?: string; trailing?: JSX.Element }) {
  return (
    <View class="flex-row items-start justify-between gap-3">
      <View class="flex-1 gap-1">
        <Text class="text-2xl font-semibold text-foreground">{props.title}</Text>
        {props.subtitle ? <Text class="text-sm text-muted-foreground">{props.subtitle}</Text> : null}
      </View>
      {props.trailing ? props.trailing : null}
    </View>
  );
}
