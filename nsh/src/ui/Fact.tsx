import { Text, View } from "nsh";

export function Fact(props: { label: string; value: string }) {
  return (
    <View class="flex-row items-start justify-between gap-3 border-b border-border py-2">
      <Text class="text-sm text-muted-foreground">{props.label}</Text>
      <Text class="flex-1 text-right text-sm text-foreground">{props.value}</Text>
    </View>
  );
}
