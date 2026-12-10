import { Text, View } from "nsh";

export function MetricBar(props: { label: string; percent: number; detail: string }) {
  const clamped = () => Math.max(0, Math.min(100, props.percent));
  return (
    <View class="gap-2">
      <View class="flex-row items-center justify-between gap-2">
        <Text class="text-xs text-muted-foreground">{props.label}</Text>
        <Text class="text-sm font-medium text-foreground">{props.detail}</Text>
      </View>
      <View class="h-1.5 overflow-hidden rounded-full bg-muted">
        <View class="h-full rounded-full bg-primary" style={{ width: `${clamped()}%` }} />
      </View>
    </View>
  );
}
