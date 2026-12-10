import { signal } from "nsh";
import { available, fieldText, type Field, type InfoItem } from "../model/types";
import { maskIdentifiers } from "./preferences";

/**
 * A fixed-width mask. The width must not follow the value, or the mask would
 * leak its length.
 */
const MASK = "••••••••••••";

/**
 * Identifiers the user uncovered in this session. A refresh, a page change or
 * a reload clears it, so a value is never left visible by default.
 */
const revealedIds = signal<string[]>([]);

export function resetRevealed(): void {
  revealedIds.set([]);
}

export function isRevealed(id: string): boolean {
  return revealedIds().includes(id);
}

export function toggleRevealed(id: string): void {
  revealedIds.update((ids) => (ids.includes(id) ? ids.filter((entry) => entry !== id) : [...ids, id]));
}

function mask(field: Field<string>): Field<string> {
  return field.state === "available" ? available(MASK) : field;
}

/** What a row shows: masked until revealed, and only while the setting is on. */
export function displayedValue(item: InfoItem): Field<string> {
  if (!item.sensitive || !maskIdentifiers()) return item.value;
  return isRevealed(item.id) ? item.value : mask(item.value);
}

export function displayedText(item: InfoItem): string {
  return fieldText(displayedValue(item));
}

/**
 * What a copy or an export writes. Identifiers stay masked even when the user
 * revealed them on screen, because the clipboard outlives the view.
 */
export function redactedItem(item: InfoItem): InfoItem {
  if (!item.sensitive || !maskIdentifiers()) return item;
  return { ...item, value: mask(item.value) };
}
