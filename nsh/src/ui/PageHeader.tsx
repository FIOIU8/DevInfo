import { Text, View } from "nsh";
import type { JSX } from "nsh/jsx-runtime";

/**
 * The head of a page: a title, a line of context, and at most one action. The
 * action sits on the title's baseline so a long subtitle never pushes it down.
 */
export function PageHeader(props: { title: string; subtitle?: string; trailing?: JSX.Element }) {
  return (
    <View class="gap-1">
      <View class="flex-row items-center justify-between gap-3">
        <Text
          role="header"
          accessibilityLevel={1}
          class="flex-1 text-xl font-semibold tracking-tight text-foreground"
        >
          {props.title}
        </Text>
        {props.trailing ? props.trailing : null}
      </View>
      {props.subtitle ? <Text class="text-sm text-muted-foreground">{props.subtitle}</Text> : null}
    </View>
  );
}
