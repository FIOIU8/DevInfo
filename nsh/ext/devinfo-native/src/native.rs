use std::sync::{Mutex, MutexGuard, OnceLock};
use std::time::{SystemTime, UNIX_EPOCH};

use sysinfo::{CpuRefreshKind, Disks, Networks, System};

use crate::model::{
    CoreSample, FieldValue, InfoItem, LiveSnapshot, Metric, PlatformSnapshot, Snapshot,
};

static SYSTEM: OnceLock<Mutex<Option<System>>> = OnceLock::new();
static HISTORY: Mutex<Vec<u32>> = Mutex::new(Vec::new());

#[cfg(target_os = "android")]
fn new_system() -> Option<System> {
    // Android's seccomp policy blocks kcmp(2), which process enumeration uses.
    // The app reads processes from Android's own managers instead.
    System::new_with_specifics(
        sysinfo::RefreshKind::nothing()
            .with_cpu(CpuRefreshKind::nothing().with_usage().with_frequency())
            .with_memory(sysinfo::MemoryRefreshKind::nothing().with_ram().with_swap()),
    )
    .ok()
}

#[cfg(not(target_os = "android"))]
fn new_system() -> Option<System> {
    System::new_all().ok()
}

fn system() -> &'static Mutex<Option<System>> {
    SYSTEM.get_or_init(|| Mutex::new(new_system()))
}

#[cfg(target_os = "android")]
fn refresh_system(sys: &mut System) {
    sys.refresh_cpu_specifics(CpuRefreshKind::nothing().with_usage().with_frequency());
    sys.refresh_memory();
}

#[cfg(not(target_os = "android"))]
fn refresh_system(sys: &mut System) {
    sys.refresh_all();
}

fn lock_system() -> MutexGuard<'static, Option<System>> {
    system()
        .lock()
        .unwrap_or_else(|poisoned| poisoned.into_inner())
}

fn push(items: &mut Vec<InfoItem>, section: &str, id: &str, label: &str, value: FieldValue) {
    items.push(InfoItem::new(section, id, label, value));
}

pub fn snapshot(section: &str) -> Snapshot {
    let mut guard = lock_system();
    let Some(sys) = guard.as_mut() else {
        return empty_snapshot(section);
    };
    refresh_system(sys);

    let os_name = System::name().unwrap_or_else(|_| std::env::consts::OS.to_owned());
    let os_version = System::os_version().unwrap_or_else(|_| "unknown".to_owned());
    let arch = System::cpu_arch();
    let host = System::host_name().unwrap_or_else(|_| "unknown".to_owned());
    let platform = PlatformSnapshot {
        os: os_name.clone(),
        arch: arch.clone(),
        version: os_version.clone(),
        host: host.clone(),
    };

    let cpu_brand = sys
        .cpus()
        .first()
        .map(|cpu| cpu.brand().to_owned())
        .filter(|brand| !brand.is_empty())
        .unwrap_or_else(|| "Unknown CPU".to_owned());
    let core_count = sys.cpus().len();
    let cpu_frequency = sys
        .cpus()
        .first()
        .map(|cpu| format_frequency(cpu.frequency()))
        .unwrap_or_else(|| "unknown".to_owned());

    let total_memory = sys.total_memory();
    let used_memory = sys.used_memory();
    let total_swap = sys.total_swap();
    let used_swap = sys.used_swap();

    let disks = Disks::new_with_refreshed_list().ok();
    let (disk_total, disk_free) = disks.as_ref().map(disk_totals).unwrap_or((0, 0));
    let disk_used = disk_total.saturating_sub(disk_free);

    let networks = Networks::new_with_refreshed_list().ok();
    let interface_count = networks
        .as_ref()
        .map(|networks| networks.len())
        .unwrap_or(0);
    let mut received = 0;
    let mut transmitted = 0;
    if let Some(networks) = &networks {
        for (_, data) in networks {
            received += data.total_received();
            transmitted += data.total_transmitted();
        }
    }

    let mut items = Vec::new();

    push(
        &mut items,
        "device",
        "os",
        "Operating system",
        FieldValue::available(format!("{os_name} {os_version}")),
    );
    push(
        &mut items,
        "device",
        "kernel",
        "Kernel",
        match System::kernel_version() {
            Ok(version) => FieldValue::available(version),
            Err(_) => FieldValue::unavailable("The platform does not report a kernel version"),
        },
    );
    push(
        &mut items,
        "device",
        "arch",
        "Architecture",
        FieldValue::available(arch),
    );
    push(
        &mut items,
        "device",
        "host",
        "Host name",
        FieldValue::available(host),
    );
    push(
        &mut items,
        "device",
        "uptime",
        "Uptime",
        FieldValue::available(format_uptime(System::uptime().unwrap_or(0))),
    );
    push(
        &mut items,
        "device",
        "cpu",
        "Processor",
        FieldValue::available(cpu_brand.clone()),
    );
    push(
        &mut items,
        "device",
        "cores",
        "Logical cores",
        FieldValue::available(core_count.to_string()),
    );

    push(
        &mut items,
        "display",
        "resolution",
        "Display resolution",
        FieldValue::unavailable("Needs a platform display API (M3)"),
    );
    push(
        &mut items,
        "display",
        "window",
        "Window",
        FieldValue::available("Read windowSize() in TSX"),
    );
    push(
        &mut items,
        "display",
        "ratio",
        "Pixel ratio",
        FieldValue::available("Read pixelRatio() in TSX"),
    );

    push(
        &mut items,
        "soc",
        "cpu-brand",
        "CPU",
        FieldValue::available(cpu_brand),
    );
    push(
        &mut items,
        "soc",
        "cpu-frequency",
        "CPU frequency",
        FieldValue::available(cpu_frequency),
    );
    push(
        &mut items,
        "soc",
        "memory",
        "Memory",
        FieldValue::available(format!(
            "{} / {}",
            format_bytes(used_memory),
            format_bytes(total_memory)
        )),
    );
    push(
        &mut items,
        "soc",
        "swap",
        "Swap",
        FieldValue::available(format!(
            "{} / {}",
            format_bytes(used_swap),
            format_bytes(total_swap)
        )),
    );
    push(
        &mut items,
        "soc",
        "storage",
        "Storage",
        FieldValue::available(format!(
            "{} / {}",
            format_bytes(disk_used),
            format_bytes(disk_total)
        )),
    );
    push(
        &mut items,
        "soc",
        "storage-free",
        "Storage free",
        FieldValue::available(format_bytes(disk_free)),
    );

    push(&mut items, "power", "battery", "Battery", battery());
    push(
        &mut items,
        "power",
        "interfaces",
        "Network interfaces",
        FieldValue::available(interface_count.to_string()),
    );
    push(
        &mut items,
        "power",
        "received",
        "Received",
        FieldValue::available(format_bytes(received)),
    );
    push(
        &mut items,
        "power",
        "transmitted",
        "Transmitted",
        FieldValue::available(format_bytes(transmitted)),
    );

    // Camera, sensors and identifiers come from JNI on Android; claiming they
    // are unsupported there would contradict the rows the JNI collector adds.
    if !cfg!(target_os = "android") {
        push(
            &mut items,
            "identifiers",
            "identifiers",
            "Identifiers",
            FieldValue::unsupported(std::env::consts::OS),
        );
        push(
            &mut items,
            "camera",
            "camera",
            "Camera",
            FieldValue::unsupported(std::env::consts::OS),
        );
        push(
            &mut items,
            "sensors",
            "sensors",
            "Sensors",
            FieldValue::unsupported(std::env::consts::OS),
        );
    }
    push(
        &mut items,
        "apps",
        "collector",
        "Collector version",
        FieldValue::available(env!("CARGO_PKG_VERSION")),
    );

    #[cfg(target_os = "android")]
    items.extend(crate::android::items());

    if section != "all" {
        items.retain(|item| item.section == section);
    }

    Snapshot {
        platform,
        items,
        metrics: metrics(sys, disk_total, disk_free),
    }
}

pub fn live() -> LiveSnapshot {
    let mut guard = lock_system();
    let Some(sys) = guard.as_mut() else {
        return empty_live();
    };
    sys.refresh_cpu_specifics(CpuRefreshKind::nothing().with_usage().with_frequency());
    std::thread::sleep(sysinfo::MINIMUM_CPU_UPDATE_INTERVAL);
    sys.refresh_cpu_specifics(CpuRefreshKind::nothing().with_usage().with_frequency());
    sys.refresh_memory();

    let cores: Vec<CoreSample> = sys
        .cpus()
        .iter()
        .enumerate()
        .map(|(id, cpu)| CoreSample {
            id,
            usage: cpu.usage(),
            frequency: format_frequency(cpu.frequency()),
        })
        .collect();

    let overall = average_cpu(sys);
    let mut history_guard = HISTORY
        .lock()
        .unwrap_or_else(|poisoned| poisoned.into_inner());
    history_guard.push(overall.round().clamp(0.0, 100.0) as u32);
    if history_guard.len() > 12 {
        history_guard.remove(0);
    }
    let history = history_guard.clone();
    drop(history_guard);

    let disks = Disks::new_with_refreshed_list().ok();
    let (disk_total, disk_free) = disks.as_ref().map(disk_totals).unwrap_or((0, 0));

    LiveSnapshot {
        metrics: metrics(sys, disk_total, disk_free),
        cores,
        history,
        timestamp: now_ms(),
    }
}

fn metrics(sys: &System, disk_total: u64, disk_free: u64) -> Vec<Metric> {
    let cpu = average_cpu(sys);
    let memory = percent(sys.used_memory(), sys.total_memory());
    let disk_used = disk_total.saturating_sub(disk_free);

    let mut metrics = vec![
        Metric::new(
            "cpu",
            "CPU",
            cpu,
            format!("{:.0}% · {} cores", cpu, sys.cpus().len()),
        ),
        Metric::new(
            "memory",
            "Memory",
            memory,
            format!(
                "{} / {}",
                format_bytes(sys.used_memory()),
                format_bytes(sys.total_memory())
            ),
        ),
        Metric::new(
            "storage",
            "Storage",
            percent(disk_used, disk_total),
            format!("{} / {}", format_bytes(disk_used), format_bytes(disk_total)),
        ),
    ];

    if let Some(level) = battery_percent() {
        metrics.push(Metric::new(
            "battery",
            "Battery",
            f32::from(level),
            format!("{level}%"),
        ));
    }

    metrics
}

fn average_cpu(sys: &System) -> f32 {
    let cpus = sys.cpus();
    if cpus.is_empty() {
        return 0.0;
    }
    let total: f64 = cpus.iter().map(|cpu| f64::from(cpu.usage())).sum();
    (total / cpus.len() as f64) as f32
}

fn percent(used: u64, total: u64) -> f32 {
    if total == 0 {
        0.0
    } else {
        (used as f64 / total as f64 * 100.0) as f32
    }
}

fn disk_totals(disks: &Disks) -> (u64, u64) {
    let mut total = 0;
    let mut free = 0;
    for disk in disks {
        total += disk.total_space();
        free += disk.available_space();
    }
    (total, free)
}

fn empty_snapshot(section: &str) -> Snapshot {
    let mut items = vec![InfoItem::new(
        "device",
        "collector",
        "Collector",
        FieldValue::unavailable("System information is unavailable"),
    )];
    if section != "all" {
        items.retain(|item| item.section == section);
    }
    Snapshot {
        platform: PlatformSnapshot {
            os: std::env::consts::OS.to_owned(),
            arch: std::env::consts::ARCH.to_owned(),
            version: "unknown".to_owned(),
            host: "unknown".to_owned(),
        },
        items,
        metrics: Vec::new(),
    }
}

fn empty_live() -> LiveSnapshot {
    LiveSnapshot {
        metrics: Vec::new(),
        cores: Vec::new(),
        history: Vec::new(),
        timestamp: now_ms(),
    }
}

fn format_frequency(mhz: u64) -> String {
    if mhz >= 1000 {
        format!("{:.2} GHz", mhz as f64 / 1000.0)
    } else {
        format!("{mhz} MHz")
    }
}

pub(crate) fn format_bytes(bytes: u64) -> String {
    const UNITS: [&str; 5] = ["B", "KB", "MB", "GB", "TB"];
    let mut size = bytes as f64;
    let mut unit = 0;
    while size >= 1024.0 && unit < UNITS.len() - 1 {
        size /= 1024.0;
        unit += 1;
    }
    if unit == 0 {
        format!("{bytes} {}", UNITS[unit])
    } else {
        format!("{size:.1} {}", UNITS[unit])
    }
}

fn format_uptime(seconds: u64) -> String {
    let days = seconds / 86_400;
    let hours = (seconds % 86_400) / 3_600;
    let minutes = (seconds % 3_600) / 60;
    format!("{days}d {hours:02}h {minutes:02}m")
}

fn now_ms() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|duration| duration.as_millis() as u64)
        .unwrap_or(0)
}

fn battery_percent() -> Option<u8> {
    match battery() {
        FieldValue::Available { value } => value
            .split('%')
            .next()
            .and_then(|number| number.trim().parse().ok()),
        _ => None,
    }
}

#[cfg(target_os = "linux")]
fn battery() -> FieldValue {
    use std::fs;

    let Ok(entries) = fs::read_dir("/sys/class/power_supply") else {
        return FieldValue::unavailable("No power-supply directory");
    };

    for entry in entries.flatten() {
        let name = entry.file_name().to_string_lossy().to_string();
        if !name.starts_with("BAT") {
            continue;
        }
        let base = entry.path();
        let Ok(capacity) = fs::read_to_string(base.join("capacity")) else {
            continue;
        };
        let status = fs::read_to_string(base.join("status"))
            .map(|status| status.trim().to_owned())
            .unwrap_or_default();
        let suffix = if status.is_empty() {
            String::new()
        } else {
            format!(" · {status}")
        };
        return FieldValue::available(format!("{}%{suffix}", capacity.trim()));
    }

    FieldValue::unavailable("No battery exposed by this system")
}

#[cfg(target_os = "windows")]
fn battery() -> FieldValue {
    use windows_sys::Win32::System::Power::{GetSystemPowerStatus, SYSTEM_POWER_STATUS};

    // SAFETY: the struct is plain-old data, and the API writes it when it returns success.
    let mut status = unsafe { std::mem::zeroed::<SYSTEM_POWER_STATUS>() };
    let ok = unsafe { GetSystemPowerStatus(&mut status) };
    if ok == 0 {
        return FieldValue::unavailable("GetSystemPowerStatus failed");
    }
    if status.BatteryLifePercent == 255 {
        return FieldValue::unavailable("No battery reported");
    }
    let suffix = if status.ACLineStatus == 1 {
        " · charging"
    } else {
        ""
    };
    FieldValue::available(format!("{}%{suffix}", status.BatteryLifePercent))
}

#[cfg(target_os = "android")]
fn battery() -> FieldValue {
    crate::android::battery()
}

#[cfg(not(any(target_os = "linux", target_os = "windows", target_os = "android")))]
fn battery() -> FieldValue {
    FieldValue::unsupported(std::env::consts::OS)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn bytes_are_human_readable() {
        assert_eq!(format_bytes(0), "0 B");
        assert_eq!(format_bytes(1024), "1.0 KB");
        assert_eq!(format_bytes(1024 * 1024), "1.0 MB");
    }

    #[test]
    fn uptime_is_readable() {
        assert_eq!(format_uptime(0), "0d 00h 00m");
        assert_eq!(format_uptime(90_061), "1d 01h 01m");
    }

    #[test]
    fn percent_handles_empty_totals() {
        assert_eq!(percent(5, 0), 0.0);
        assert_eq!(percent(5, 10), 50.0);
    }

    #[test]
    fn frequency_switches_units() {
        assert_eq!(format_frequency(800), "800 MHz");
        assert_eq!(format_frequency(2800), "2.80 GHz");
    }
}
