/** A device field either has a value or says why it has none. */
export type Field<T> =
  | { state: "available"; value: T }
  | { state: "unavailable"; reason: string }
  | { state: "denied"; permission: string }
  | { state: "unsupported"; platform: string };

export type SectionId =
  | "device"
  | "identifiers"
  | "display"
  | "soc"
  | "power"
  | "camera"
  | "sensors"
  | "apps";

export interface SectionDef {
  id: SectionId;
  label: string;
  glyph: string;
}

export interface InfoItem {
  id: string;
  section: SectionId;
  label: string;
  value: Field<string>;
  /**
   * Set by the collector for values that identify the device or its build.
   * The UI masks them unless the user reveals them, and copies them masked.
   */
  sensitive?: boolean;
}

export interface Metric {
  id: string;
  label: string;
  percent: number;
  detail: string;
}

export interface CoreSample {
  id: number;
  usage: number;
  frequency: string;
}

export function available<T>(value: T): Field<T> {
  return { state: "available", value };
}

export function unavailable(reason: string): Field<never> {
  return { state: "unavailable", reason };
}

export function denied(permission: string): Field<never> {
  return { state: "denied", permission };
}

export function unsupported(platform: string): Field<never> {
  return { state: "unsupported", platform };
}

export function fieldText<T>(field: Field<T>, format: (value: T) => string = String): string {
  switch (field.state) {
    case "available":
      return format(field.value);
    case "unavailable":
      return field.reason;
    case "denied":
      return `permission: ${field.permission}`;
    case "unsupported":
      return `unsupported on ${field.platform}`;
  }
}
