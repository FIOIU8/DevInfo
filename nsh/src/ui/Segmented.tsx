import { Text, View } from "nsh";
import { Tab, Tabs } from "nsh/base";

export interface SegmentOption {
  id: string;
  label: string;
}

/**
 * A segmented control built on `nsh/base`'s tab list: the options sit on a muted
 * track, and the selected one lifts onto the card surface with a hairline border.
 * The selected surface is drawn on the option itself rather than by a moving
 * indicator, so it is correct whether the options take one row or several — the
 * detail sections take three on a phone — and does not move when a label
 * changes language.
 *
 * The tab list keeps the platform's keyboard: the arrow keys move between the
 * options and each option is read as a tab with its selected state.
 */
export function Segmented(props: {
  options: SegmentOption[];
  selected: string;
  onSelect: (id: string) => void;
  testIDPrefix: string;
  accessibilityLabel?: string;
  wrap?: boolean;
}) {
  const optionClass = (active: boolean) => {
    const layout = (props.wrap ? "justify-center" : "flex-1 justify-center") + " rounded-(--radius) border px-2.5 py-1.5";
    const surface = active ? "border-border bg-card" : "border-transparent hover:bg-accent active:bg-secondary";
    return `${layout} ${surface}`;
  };

  return (
    <View class="rounded-(--radius) bg-muted p-0.5">
      <Tabs
        accessibilityLabel={props.accessibilityLabel}
        class={props.wrap ? "flex-row flex-wrap gap-0.5" : "flex-row gap-0.5"}
      >
        {props.options.map((option) => {
          const active = () => props.selected === option.id;
          return (
            <Tab
              testID={`${props.testIDPrefix}-${option.id}`}
              selected={active()}
              onPress={() => props.onSelect(option.id)}
              class={optionClass(active())}
            >
              <Text class={active() ? "text-xs font-medium text-foreground" : "text-xs text-muted-foreground"}>
                {option.label}
              </Text>
            </Tab>
          );
        })}
      </Tabs>
    </View>
  );
}
