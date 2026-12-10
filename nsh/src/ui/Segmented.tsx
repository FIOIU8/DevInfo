import { Text, View } from "nsh";

export interface SegmentOption {
  id: string;
  label: string;
}

export function Segmented(props: {
  options: SegmentOption[];
  selected: string;
  onSelect: (id: string) => void;
  testIDPrefix: string;
}) {
  return (
    <View class="flex-row flex-wrap gap-1 rounded-lg bg-muted p-1">
      {props.options.map((option) => {
        const active = () => props.selected === option.id;
        return (
          <View
            testID={`${props.testIDPrefix}-${option.id}`}
            role="button"
            onPress={() => props.onSelect(option.id)}
            class={active() ? "rounded-md bg-background px-3 py-1.5" : "rounded-md px-3 py-1.5"}
          >
            <Text class={active() ? "text-sm font-medium text-foreground" : "text-sm text-muted-foreground"}>{option.label}</Text>
          </View>
        );
      })}
    </View>
  );
}
