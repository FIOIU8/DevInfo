import { t } from "../i18n";
import type { SectionDef } from "./types";

/**
 * Section metadata lives in one place so the filter tabs, the overview counts
 * and the collector's `sections` capability cannot drift apart. Labels resolve
 * on each call, so switching language re-renders them.
 */
export function sections(): SectionDef[] {
  return [
    { id: "device", label: t("sectionDevice"), glyph: "▣" },
    { id: "identifiers", label: t("sectionIdentifiers"), glyph: "⌗" },
    { id: "display", label: t("sectionDisplay"), glyph: "▤" },
    { id: "soc", label: t("sectionSoc"), glyph: "◈" },
    { id: "power", label: t("sectionPower"), glyph: "◉" },
    { id: "camera", label: t("sectionCamera"), glyph: "◎" },
    { id: "sensors", label: t("sectionSensors"), glyph: "⌁" },
    { id: "apps", label: t("sectionApps"), glyph: "▦" },
  ];
}
