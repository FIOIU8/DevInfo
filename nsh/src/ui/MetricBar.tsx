import { Text, View } from "nsh";
import { Progress } from "nsh/base";

/**
 * A named measurement: the value in figures, a hairline track and the share it
 * fills. `nsh/base`'s `Progress` owns the range and what screen readers hear, so
 * the bar is a progress bar rather than a pair of coloured views.
 */
export function MetricBar(props: { label: string; percent: number; detail: string }) {
  const clamped = () => Math.max(0, Math.min(100, props.percent));
  return (
    <View class="gap-2">
      <View class="flex-row items-baseline justify-between gap-3">
        <Text class="text-xs text-muted-foreground">{props.label}</Text>
        <Text class="text-sm font-medium tabular-nums text-foreground">{props.detail}</Text>
      </View>
      <Progress
        accessibilityLabel={props.label}
        value={clamped()}
        trackClass="h-1 w-full overflow-hidden rounded-full bg-muted"
        indicatorClass="h-1 rounded-full bg-primary"
      />
    </View>
  );
}
