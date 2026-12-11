import { View } from "nsh";

/** The height of the chart in points; a bar's height is a share of it. */
const HEIGHT = 64;

/**
 * The recent samples of a live metric as a row of bars on a baseline. It is a
 * chart, not decoration: every bar is one sample the collector returned, and a
 * bar keeps a sliver of height at 0 % so an idle core still reads as sampled.
 */
export function HistoryBars(props: { values: number[] }) {
  const height = (value: number) => {
    const share = Math.max(0, Math.min(100, value));
    return Math.max(2, (share / 100) * HEIGHT);
  };
  return (
    <View class="flex-row items-end gap-0.5 border-b border-border" style={{ height: HEIGHT }}>
      {props.values.map((value) => (
        <View class="flex-1 bg-primary/40" style={{ height: height(value) }} />
      ))}
    </View>
  );
}
