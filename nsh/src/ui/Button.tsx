import { Text } from "nsh";
import { Button as PressTarget } from "nsh/base";
import { Icon, type IconName } from "./Icon";

export type ButtonVariant = "primary" | "secondary" | "ghost";
export type ButtonSize = "sm" | "md";

/** Shared by every variant: shape, motion and the keyboard ring. */
const BASE =
  "flex-row items-center justify-center rounded-(--radius) border transition-colors duration-150 focus-visible:ring-2 focus-visible:ring-ring disabled:opacity-50";

const VARIANT: Record<ButtonVariant, string> = {
  primary: "border-transparent bg-primary hover:bg-primary/90 active:bg-primary/80",
  secondary: "border-border bg-card hover:bg-accent active:bg-secondary",
  ghost: "border-transparent hover:bg-accent active:bg-secondary selected:bg-accent",
};

const SIZE: Record<ButtonSize, string> = {
  sm: "h-7 gap-1 px-2",
  md: "h-9 gap-1.5 px-3",
};

const TEXT_SIZE: Record<ButtonSize, string> = {
  sm: "text-xs",
  md: "text-sm",
};

/**
 * The label colour is decided here rather than inherited: a text child does not
 * take its colour from the press target, so `hover:` and `selected:` on the
 * target would leave the label behind.
 */
function labelClass(variant: ButtonVariant, selected: boolean, size: ButtonSize): string {
  const tone =
    variant === "primary"
      ? "text-primary-foreground"
      : variant === "ghost" && !selected
        ? "text-muted-foreground"
        : "text-foreground";
  return `${TEXT_SIZE[size]} font-medium ${tone}`;
}

/**
 * The one press target of the app. `nsh/base`'s `Button` owns the platform
 * behaviour — presses, keyboard activation, the disabled, selected and busy
 * states, the button role screen readers hear — and this component owns the
 * look, so every button reacts to hover, press, focus and disabled the same way.
 *
 * Callers may append `class`; later classes win, which is how a full-width row
 * button turns the label and the icon apart (`justify-between`).
 */
export function Button(props: {
  label?: string;
  icon?: IconName;
  iconPosition?: "start" | "end";
  variant?: ButtonVariant;
  size?: ButtonSize;
  selected?: boolean;
  disabled?: boolean;
  busy?: boolean;
  testID?: string;
  accessibilityLabel?: string;
  class?: string;
  onPress: () => void;
}) {
  const variant = () => props.variant ?? "secondary";
  const size = () => props.size ?? "md";
  const iconTone = () => {
    if (variant() === "primary") return "onPrimary";
    if (variant() === "ghost" && !props.selected) return "muted";
    return "foreground";
  };
  const glyph = () =>
    props.icon ? <Icon name={props.icon} size={size() === "sm" ? 14 : 15} tone={iconTone()} /> : null;

  return (
    <PressTarget
      testID={props.testID}
      selected={props.selected}
      busy={props.busy}
      disabled={props.disabled === true || props.busy === true}
      accessibilityLabel={props.accessibilityLabel}
      onPress={props.onPress}
      class={`${BASE} ${VARIANT[variant()]} ${SIZE[size()]}${props.class ? ` ${props.class}` : ""}`}
    >
      {props.iconPosition === "end" ? null : glyph()}
      {props.label ? (
        <Text class={labelClass(variant(), props.selected === true, size())}>{props.label}</Text>
      ) : null}
      {props.iconPosition === "end" ? glyph() : null}
    </PressTarget>
  );
}
