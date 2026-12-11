import { Text, View } from "nsh";

/**
 * What a list says when it has nothing to show: still reading, nothing reported,
 * or why the read failed. A failure is the only state that gets a colour, so an
 * empty list stays quiet and an error cannot be mistaken for one.
 */
export function Empty(props: { message: string; tone?: "muted" | "danger"; busy?: boolean }) {
  const tone = () => (props.tone === "danger" ? "text-destructive" : "text-muted-foreground");
  return (
    <View class="flex-row items-center gap-2 py-1">
      {props.busy ? <View class="size-1.5 rounded-full bg-primary animate-pulse" /> : null}
      <Text class={`flex-1 text-sm ${tone()}`}>{props.message}</Text>
    </View>
  );
}
