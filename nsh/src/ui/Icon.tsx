import { Canvas, Path2D, token } from "nsh";

/**
 * Line icons on a 24 × 24 grid, drawn with the platform's own 2D canvas so
 * they stay sharp at any density. The geometry is drawn for this app (Feather's
 * MIT stroke language) rather than pulled from an icon set, so the weight and
 * terminal shapes match the rest of the interface.
 *
 * A canvas cannot inherit `currentColor`, so the stroke reads a theme token
 * instead: `token()` is reactive, which re-runs `draw` when the appearance or
 * the theme changes.
 */
export type IconName =
  | "overview"
  | "details"
  | "live"
  | "settings"
  | "about"
  | "refresh"
  | "copy"
  | "check"
  | "pause"
  | "play"
  | "search"
  | "chevron"
  | "external";

/** A circle as path data, so one string can hold several subpaths. */
function circle(cx: number, cy: number, r: number): string {
  return `M${cx - r} ${cy}a${r} ${r} 0 1 0 ${r * 2} 0a${r} ${r} 0 1 0 ${-r * 2} 0`;
}

const ICONS: Record<IconName, string> = {
  // Four panes.
  overview: "M3 3h7v7H3zM14 3h7v7h-7zM3 14h7v7H3zM14 14h7v7h-7z",
  // A list: three lines and three ticks.
  details: "M9 5h12M9 12h12M9 19h12M4 5h1M4 12h1M4 19h1",
  // An activity trace.
  live: "M2 12h4l3 8 4-16 3 8h6",
  // Two sliders with their handles.
  settings: `M4 8h16M4 16h16${circle(9, 8, 2)}${circle(15, 16, 2)}`,
  // Outlined information mark.
  about: `${circle(12, 12, 9)}M12 11v5M11.5 8h1`,
  // A circular arrow.
  refresh: "M20 12a8 8 0 1 1-2.3-5.7M20 4v5h-5",
  // Two sheets.
  copy: "M9 9h11v11H9zM5 15V5h10",
  check: "M4 12.5l5 5L20 6.5",
  pause: "M9 5v14M15 5v14",
  play: "M8 5l11 7-11 7z",
  // A magnifier.
  search: `${circle(11, 11, 7)}M21 21l-4.3-4.3`,
  chevron: "M9 6l6 6-6 6",
  external: "M14 4h6v6M20 4l-9 9M18 13v6H5V6h6",
};

export type IconTone = "foreground" | "muted" | "primary" | "onPrimary" | "danger";

function stroke(tone: IconTone): string {
  switch (tone) {
    case "muted":
      return token("muted-foreground");
    case "primary":
      return token("primary");
    case "onPrimary":
      return token("primary-foreground");
    case "danger":
      return token("destructive");
    default:
      return token("foreground");
  }
}

export function Icon(props: { name: IconName; size?: number; tone?: IconTone; strokeWidth?: number }) {
  const side = () => props.size ?? 20;
  return (
    <Canvas
      style={{ width: side(), height: side() }}
      draw={(cx, box) => {
        const edge = Math.min(box.width, box.height);
        cx.clearRect(0, 0, box.width, box.height);
        if (edge <= 0) return;
        const scale = edge / 24;
        cx.save();
        cx.translate((box.width - edge) / 2, (box.height - edge) / 2);
        cx.scale(scale, scale);
        cx.strokeStyle = stroke(props.tone ?? "foreground");
        cx.lineWidth = props.strokeWidth ?? 1.7;
        cx.lineCap = "round";
        cx.lineJoin = "round";
        cx.stroke(new Path2D(ICONS[props.name]));
        cx.restore();
      }}
    />
  );
}
