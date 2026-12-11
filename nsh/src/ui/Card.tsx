import { Text, View } from "nsh";
import type { JSX } from "nsh/jsx-runtime";

/**
 * A surface group: one radius, one hairline border, one padding step. Cards are
 * the only place that draws a surface, so nothing else invents its own.
 *
 * The body stacks nothing by default: a list of rows keeps its hairlines tight,
 * and a body that wants a rhythm passes one (`class="gap-3"`).
 */
export function Card(props: {
  title?: string;
  subtitle?: string;
  action?: JSX.Element;
  class?: string;
  children?: JSX.Element;
}) {
  return (
    <View class={`rounded-(--radius) border border-border bg-card p-4${props.class ? ` ${props.class}` : ""}`}>
      {props.title ? (
        <View class="flex-row items-start justify-between gap-3 pb-3">
          <View class="flex-1 gap-0.5">
            <Text role="header" accessibilityLevel={2} class="text-sm font-medium text-foreground">
              {props.title}
            </Text>
            {props.subtitle ? <Text class="text-xs text-muted-foreground">{props.subtitle}</Text> : null}
          </View>
          {props.action ? props.action : null}
        </View>
      ) : null}
      {props.children}
    </View>
  );
}
