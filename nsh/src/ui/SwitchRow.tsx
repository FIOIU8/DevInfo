import { Text, View } from "nsh";
import { Switch } from "nsh/base";

/**
 * A setting that takes effect at once. `nsh/base`'s `Switch` owns the role, the
 * keyboard and the pressed state; the track and the thumb follow the value from
 * here, so the knob never animates through a position the value does not have.
 */
export function SwitchRow(props: {
  testID: string;
  label: string;
  value: boolean;
  onToggle: () => void;
}) {
  const track = () =>
    "h-full w-full flex-row items-center rounded-full p-0.5 " +
    (props.value ? "justify-end bg-primary" : "justify-start bg-muted");

  return (
    <View class="flex-row items-center justify-between gap-4 border-b border-border py-3 last:border-b-0">
      <Text class="flex-1 text-sm text-foreground">{props.label}</Text>
      <Switch
        testID={props.testID}
        checked={props.value}
        accessibilityLabel={props.label}
        hitSlop={8}
        class="h-5 w-9"
        trackClass={track()}
        thumbClass="size-4 rounded-full border border-border bg-card dark:border-transparent dark:bg-foreground"
        onChange={props.onToggle}
      />
    </View>
  );
}
