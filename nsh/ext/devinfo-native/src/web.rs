//! The web runtime has no `/proc`, Win32 or JNI. M4 replaces this with the
//! browser adapter; until then it reports the environment it does know.

use crate::model::{FieldValue, InfoItem, LiveSnapshot, Metric, PlatformSnapshot, Snapshot};

pub fn snapshot(section: &str) -> Snapshot {
    let mut items = vec![
        InfoItem::new(
            "device",
            "runtime",
            "Runtime",
            FieldValue::available("Native Shell web"),
        ),
        InfoItem::new(
            "device",
            "arch",
            "Architecture",
            FieldValue::available(std::env::consts::ARCH),
        ),
        InfoItem::new(
            "display",
            "window",
            "Window",
            FieldValue::unavailable("Read windowSize() in TSX"),
        ),
        InfoItem::new(
            "power",
            "battery",
            "Battery",
            FieldValue::unsupported("web"),
        ),
        InfoItem::new(
            "sensors",
            "sensors",
            "Sensors",
            FieldValue::unsupported("web"),
        ),
    ];

    if section != "all" {
        items.retain(|item| item.section == section);
    }

    Snapshot {
        platform: PlatformSnapshot {
            os: "web".to_owned(),
            arch: std::env::consts::ARCH.to_owned(),
            version: "0.0".to_owned(),
            host: "browser".to_owned(),
        },
        items,
        metrics: Vec::<Metric>::new(),
    }
}

pub fn live() -> LiveSnapshot {
    LiveSnapshot {
        metrics: Vec::new(),
        cores: Vec::new(),
        history: Vec::new(),
        timestamp: 0,
    }
}
