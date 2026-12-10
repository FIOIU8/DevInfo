import { t } from "../i18n";
import type { SectionDef } from "./types";

/**
 * Section metadata lives in one place so the filter tabs, the overview counts
 * and the collector's `sections` capability cannot drift apart. Labels resolve
 * on each call, so switching language re-renders them.
 */
export function sections(): SectionDef[] {
  return [
    { id: "device", label: t("sectionDevice") },
    { id: "identifiers", label: t("sectionIdentifiers") },
    { id: "display", label: t("sectionDisplay") },
    { id: "soc", label: t("sectionSoc") },
    { id: "power", label: t("sectionPower") },
    { id: "camera", label: t("sectionCamera") },
    { id: "sensors", label: t("sectionSensors") },
    { id: "apps", label: t("sectionApps") },
  ];
}
