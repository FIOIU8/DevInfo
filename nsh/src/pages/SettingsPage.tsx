import { setColorScheme, Text, View } from "nsh";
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

function ToggleRow(props: { testID: string; label: string; value: boolean; onToggle: () => void }) {
  return (
    <View class="flex-row items-center justify-between gap-3 py-2">
      <Text class="text-sm text-foreground">{props.label}</Text>
      <View
        testID={props.testID}
        role="button"
        onPress={props.onToggle}
        class={props.value ? "flex-row justify-end rounded-full bg-primary p-0.5" : "flex-row justify-start rounded-full bg-muted p-0.5"}
        style={{ width: 44, height: 26 }}
      >
        <View
          class={props.value ? "rounded-full bg-primary-foreground" : "rounded-full bg-card"}
          style={{ width: 22, height: 22 }}
        />
      </View>
    </View>
  );
}

export function SettingsPage() {
  return (
    <View testID="settings-page" class="gap-4">
      <PageHeader title={t("settingsTitle")} subtitle={t("settingsNote")} />

      <Card title={t("appearance")}>
        <Segmented
          testIDPrefix="appearance"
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
        <ToggleRow
          testID="mask-identifiers"
          label={t("maskIdentifiers")}
          value={maskIdentifiers()}
          onToggle={() => {
            maskIdentifiers.update((value) => !value);
            savePreference("maskIdentifiers", String(maskIdentifiers()));
          }}
        />
        <ToggleRow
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
