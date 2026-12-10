import { signal, Text, View } from "nsh";
import { t, type MessageKey } from "../i18n";
import { nativeLive, type NativeLive } from "../services/native";
import { route } from "../shell/route";
import { Card } from "../ui/Card";
import { Icon } from "../ui/Icon";
import { MetricBar } from "../ui/MetricBar";
import { PageHeader } from "../ui/PageHeader";
import { Segmented } from "../ui/Segmented";

const INTERVALS: { id: string; ms: number; labelKey: MessageKey }[] = [
  { id: "1s", ms: 1000, labelKey: "seconds1" },
  { id: "2s", ms: 2000, labelKey: "seconds2" },
  { id: "5s", ms: 5000, labelKey: "seconds5" },
];

const paused = signal(false);
const intervalId = signal("2s");
const sample = signal<NativeLive | null>(null);
const sampleError = signal<string | null>(null);

let timer: number | null = null;

const periodMs = () => INTERVALS.find((entry) => entry.id === intervalId())?.ms ?? 2000;

function clearTimer(): void {
  if (timer === null) return;
  clearTimeout(timer);
  timer = null;
}

/**
 * A self-scheduling chain, not a fixed interval: the next sample is queued only
 * after the previous one returns, so a slow host cannot pile up callbacks.
 * Sampling stops when the page is hidden or paused.
 */
function schedule(): void {
  clearTimer();
  if (paused() || route() !== "live") return;
  timer = setTimeout(sampleOnce, periodMs());
}

function sampleOnce(): void {
  timer = null;
  nativeLive()
    .then((value) => {
      sample.set(value);
      sampleError.set(null);
    })
    .catch((error: unknown) => {
      sampleError.set(error instanceof Error ? error.message : String(error));
    })
    .then(() => schedule());
}

/** Resumes the loop after a pause, an interval change or a return to the page. */
function resumeSampling(): void {
  if (timer !== null || paused() || route() !== "live") return;
  if (sample() === null) sampleOnce();
  else schedule();
}

const cores = () => sample()?.cores ?? [];
const history = () => sample()?.history ?? [];
const cpuMetric = () => sample()?.metrics.find((metric) => metric.id === "cpu");

export function LivePage() {
  resumeSampling();

  return (
    <View testID="live-page" class="gap-4">
      <PageHeader
        title={t("liveMetrics")}
        subtitle={t("realtimeNote")}
        trailing={
          <View
            testID="pause-toggle"
            role="button"
            onPress={() => {
              const next = !paused();
              paused.set(next);
              if (next) clearTimer();
              else resumeSampling();
            }}
            class={paused() ? "flex-row items-center gap-1.5 rounded-xl bg-primary px-3 py-2" : "flex-row items-center gap-1.5 rounded-xl border border-border bg-card px-3 py-2"}
          >
            <Icon name={paused() ? "play" : "pause"} size={14} tone={paused() ? "onPrimary" : "foreground"} />
            <Text class={paused() ? "text-sm text-primary-foreground" : "text-sm text-foreground"}>
              {paused() ? t("resume") : t("pause")}
            </Text>
          </View>
        }
      />

      <Card title={t("cpu")} subtitle={t("cpuNote")}>
        <MetricBar
          label={t("overall")}
          percent={paused() ? 0 : (cpuMetric()?.percent ?? 0)}
          detail={paused() ? t("paused") : (cpuMetric()?.detail ?? t("loading"))}
        />
        {history().length > 0 ? (
          <View class="flex-row items-end gap-1" style={{ height: 96 }}>
            {history().map((value) => (
              <View class="flex-1 rounded-t bg-primary/60" style={{ height: `${paused() ? 4 : value}%` }} />
            ))}
          </View>
        ) : (
          <Text class="text-sm text-muted-foreground">{sampleError() ?? t("loading")}</Text>
        )}
      </Card>

      <Card title={t("coresTitle")} subtitle={`${cores().length} ${t("cores")}`}>
        {cores().length > 0 ? (
          <View class="gap-3">
            {cores().map((core) => (
              <MetricBar label={`${t("core")} ${core.id}`} percent={paused() ? 0 : core.usage} detail={core.frequency} />
            ))}
          </View>
        ) : (
          <Text class="text-sm text-muted-foreground">{sampleError() ?? t("loading")}</Text>
        )}
      </Card>

      <Card title={t("refresh")}>
        <Segmented
          testIDPrefix="interval"
          selected={intervalId()}
          onSelect={(id) => {
            intervalId.set(id);
            clearTimer();
            resumeSampling();
          }}
          options={INTERVALS.map((entry) => ({ id: entry.id, label: t(entry.labelKey) }))}
        />
        <View
          testID="live-refresh"
          role="button"
          onPress={() => {
            clearTimer();
            sampleOnce();
          }}
          class="flex-row items-center gap-1.5 self-start rounded-xl border border-border bg-card px-3 py-2"
        >
          <Icon name="refresh" size={14} tone="foreground" />
          <Text class="text-sm text-foreground">{t("refreshSample")}</Text>
        </View>
        {sampleError() ? <Text class="text-sm text-muted-foreground">{sampleError()}</Text> : null}
      </Card>
    </View>
  );
}
