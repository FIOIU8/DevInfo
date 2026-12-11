import { signal, Text, View } from "nsh";
import { Progress } from "nsh/base";
import { t, type MessageKey } from "../i18n";
import { nativeLive, type NativeLive } from "../services/native";
import { route } from "../shell/route";
import { Button } from "../ui/Button";
import { Card } from "../ui/Card";
import { Empty } from "../ui/Empty";
import { HistoryBars } from "../ui/HistoryBars";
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
/** The last sample, held while paused: a pause freezes the reading, it does not zero it. */
const cpuPercent = () => Math.round(Math.max(0, Math.min(100, cpuMetric()?.percent ?? 0)));

export function LivePage() {
  resumeSampling();

  return (
    <View testID="live-page" class="gap-5">
      <PageHeader
        title={t("liveMetrics")}
        subtitle={t("realtimeNote")}
        trailing={
          <Button
            testID="pause-toggle"
            variant={paused() ? "primary" : "secondary"}
            icon={paused() ? "play" : "pause"}
            label={paused() ? t("resume") : t("pause")}
            onPress={() => {
              const next = !paused();
              paused.set(next);
              if (next) clearTimer();
              else resumeSampling();
            }}
          />
        }
      />

      <Card title={t("cpu")} subtitle={paused() ? t("paused") : t("cpuNote")}>
        <View class="gap-4">
          <View class="flex-row items-baseline justify-between gap-3">
            <Text class="text-3xl font-semibold leading-none tracking-tight tabular-nums text-foreground">
              {cpuPercent()}%
            </Text>
            <Text class="text-xs text-muted-foreground">{t("overall")}</Text>
          </View>
          <Progress
            accessibilityLabel={t("overall")}
            value={cpuPercent()}
            trackClass="h-1 w-full overflow-hidden rounded-full bg-muted"
            indicatorClass="h-1 rounded-full bg-primary"
          />
          {history().length > 0 ? (
            <HistoryBars values={history()} />
          ) : (
            <Empty
              message={sampleError() ?? t("loading")}
              tone={sampleError() ? "danger" : "muted"}
              busy={sample() === null && !sampleError()}
            />
          )}
        </View>
      </Card>

      <Card title={t("coresTitle")} subtitle={`${cores().length} ${t("cores")}`}>
        {cores().length > 0 ? (
          cores().map((core) => (
            <View class="border-b border-border py-2.5 last:border-b-0">
              <MetricBar label={`${t("core")} ${core.id}`} percent={core.usage} detail={core.frequency} />
            </View>
          ))
        ) : (
          <Empty
            message={sampleError() ?? t("loading")}
            tone={sampleError() ? "danger" : "muted"}
            busy={sample() === null && !sampleError()}
          />
        )}
      </Card>

      <Card title={t("refresh")} class="gap-3">
        <Segmented
          testIDPrefix="interval"
          accessibilityLabel={t("refresh")}
          selected={intervalId()}
          onSelect={(id) => {
            intervalId.set(id);
            clearTimer();
            resumeSampling();
          }}
          options={INTERVALS.map((entry) => ({ id: entry.id, label: t(entry.labelKey) }))}
        />
        <Button
          testID="live-refresh"
          icon="refresh"
          label={t("refreshSample")}
          onPress={() => {
            clearTimer();
            sampleOnce();
          }}
          class="self-start"
        />
        {sampleError() ? <Empty message={sampleError() ?? ""} tone="danger" /> : null}
      </Card>
    </View>
  );
}
