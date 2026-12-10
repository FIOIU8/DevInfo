import { Text, View } from "nsh";

export interface SegmentOption {
  id: string;
  label: string;
}

/**
 * A segmented control: the options sit on a muted track, and the selected one
 * lifts onto the card surface with a hairline border instead of a hard fill.
 */
export function Segmented(props: {
  options: SegmentOption[];
  selected: string;
  onSelect: (id: string) => void;
  testIDPrefix: string;
}) {
  return (
    <View class="flex-row flex-wrap gap-1 rounded-xl bg-muted p-1.5">
      {props.options.map((option) => {
        const active = () => props.selected === option.id;
        return (
          <View
            testID={`${props.testIDPrefix}-${option.id}`}
            role="button"
            onPress={() => props.onSelect(option.id)}
            class={
              active()
                ? "rounded-lg border border-border bg-card px-3 py-1.5"
                : "rounded-lg border border-transparent px-3 py-1.5"
            }
          >
            <Text class={active() ? "text-sm font-medium text-foreground" : "text-sm text-muted-foreground"}>{option.label}</Text>
          </View>
        );
      })}
    </View>
  );
}
