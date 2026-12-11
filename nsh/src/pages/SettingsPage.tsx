import { setColorScheme, View } from "nsh";
import { language, setLanguage, t, type Language } from "../i18n";
import {
  appearance,
  maskIdentifiers,
  reduceMotion,
  savePreference,
  type Appearance,
} from "../services/preferences";
import { Card } from "../ui/Card";
import { PageHeader } from "../ui/PageHeader";
import { Segmented } from "../ui/Segmented";
import { SwitchRow } from "../ui/SwitchRow";

export function SettingsPage() {
  return (
    <View testID="settings-page" class="gap-5">
      <PageHeader title={t("settingsTitle")} subtitle={t("settingsNote")} />

      <Card title={t("appearance")}>
        <Segmented
          testIDPrefix="appearance"
          accessibilityLabel={t("appearance")}
          selected={appearance()}
          onSelect={(id) => {
            appearance.set(id as Appearance);
            setColorScheme(id as Appearance);
            savePreference("appearance", id);
          }}
          options={[
            { id: "system", label: t("system") },
            { id: "light", label: t("light") },
            { id: "dark", label: t("dark") },
          ]}
        />
      </Card>

      <Card title={t("language")}>
        <Segmented
          testIDPrefix="language"
          accessibilityLabel={t("language")}
          selected={language()}
          onSelect={(id) => {
            setLanguage(id as Language);
            savePreference("language", id);
          }}
          options={[
            { id: "en", label: t("english") },
            { id: "zh", label: t("chinese") },
            { id: "ja", label: t("japanese") },
          ]}
        />
      </Card>

      <Card title={t("privacy")} subtitle={t("privacyNote")}>
        <SwitchRow
          testID="mask-identifiers"
          label={t("maskIdentifiers")}
          value={maskIdentifiers()}
          onToggle={() => {
            maskIdentifiers.update((value) => !value);
            savePreference("maskIdentifiers", String(maskIdentifiers()));
          }}
        />
        <SwitchRow
          testID="reduce-motion"
          label={t("reduceMotion")}
          value={reduceMotion()}
          onToggle={() => {
            reduceMotion.update((value) => !value);
            savePreference("reduceMotion", String(reduceMotion()));
          }}
        />
      </Card>
    </View>
  );
}
