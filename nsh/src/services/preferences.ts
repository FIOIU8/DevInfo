import { setColorScheme, signal, Storage } from "nsh";
import { setLanguage } from "../i18n";

export type Appearance = "system" | "light" | "dark";

export const appearance = signal<Appearance>("system");
export const maskIdentifiers = signal(true);
export const reduceMotion = signal(false);

const KEYS = {
  appearance: "settings.appearance",
  maskIdentifiers: "settings.maskIdentifiers",
  reduceMotion: "settings.reduceMotion",
  language: "settings.language",
} as const;

type PreferenceKey = keyof typeof KEYS;

/**
 * Reads the saved preferences once the runtime is up. Storage keeps every app's
 * data in its own directory; a missing or damaged value simply keeps the default.
 */
export function loadPreferences(): void {
  void Promise.all([
    Storage.getItem(KEYS.appearance),
    Storage.getItem(KEYS.maskIdentifiers),
    Storage.getItem(KEYS.reduceMotion),
    Storage.getItem(KEYS.language),
  ])
    .then(([savedAppearance, savedMask, savedMotion, savedLanguage]) => {
      if (savedAppearance === "system" || savedAppearance === "light" || savedAppearance === "dark") {
        appearance.set(savedAppearance);
        setColorScheme(savedAppearance);
      }
      if (savedMask === "true" || savedMask === "false") {
        maskIdentifiers.set(savedMask === "true");
      }
      if (savedMotion === "true" || savedMotion === "false") {
        reduceMotion.set(savedMotion === "true");
      }
      if (savedLanguage === "en" || savedLanguage === "zh" || savedLanguage === "ja") {
        setLanguage(savedLanguage);
      }
    })
    .catch(() => undefined);
}

export function savePreference(key: PreferenceKey, value: string): void {
  void Storage.setItem(KEYS[key], value).catch(() => undefined);
}
