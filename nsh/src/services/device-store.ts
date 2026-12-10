import { signal } from "nsh";
import type { InfoItem, SectionId } from "../model/types";
import { nativeSnapshot, type NativeSnapshot } from "./native";
import { resetRevealed } from "./privacy";

/**
 * One snapshot feeds the overview and the details list, so both pages show the
 * same read of the device instead of racing two collectors.
 */
export const snapshot = signal<NativeSnapshot | null>(null);
export const snapshotError = signal<string | null>(null);
export const snapshotLoading = signal(false);

let started = false;

/**
 * Reads the whole device in one pass. Identifiers are re-masked on every
 * refresh: a value the user uncovered must not survive a reload.
 */
export function refreshSnapshot(): Promise<void> {
  snapshotLoading.set(true);
  snapshotError.set(null);
  return nativeSnapshot("all")
    .then((value) => {
      snapshot.set(value);
      resetRevealed();
    })
    .catch((error: unknown) => {
      snapshotError.set(error instanceof Error ? error.message : String(error));
    })
    .then(() => {
      snapshotLoading.set(false);
    });
}

/** Starts the first read once; later calls are no-ops until a refresh. */
export function ensureSnapshot(): void {
  if (started) return;
  started = true;
  void refreshSnapshot();
}

export function items(): InfoItem[] {
  return snapshot()?.items ?? [];
}

export function itemsIn(section: SectionId | "all"): InfoItem[] {
  const all = items();
  return section === "all" ? all : all.filter((item) => item.section === section);
}

export function countIn(section: SectionId): number {
  return items().filter((item) => item.section === section).length;
}

/** The first readable value for an id, or null when it is absent or unavailable. */
export function itemValue(id: string): string | null {
  const item = items().find((entry) => entry.id === id);
  return item && item.value.state === "available" ? item.value.value : null;
}
