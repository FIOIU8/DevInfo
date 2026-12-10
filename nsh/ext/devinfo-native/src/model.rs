use serde::Serialize;

/// A field with a value, or the reason it has none. TSX mirrors this union.
#[derive(Debug, Clone, Serialize)]
#[serde(tag = "state", rename_all = "camelCase")]
pub enum FieldValue {
    Available { value: String },
    Unavailable { reason: String },
    Denied { permission: String },
    Unsupported { platform: String },
}

impl FieldValue {
    pub fn available(value: impl Into<String>) -> Self {
        Self::Available {
            value: value.into(),
        }
    }

    pub fn unavailable(reason: impl Into<String>) -> Self {
        Self::Unavailable {
            reason: reason.into(),
        }
    }

    #[allow(dead_code)]
    pub fn denied(permission: impl Into<String>) -> Self {
        Self::Denied {
            permission: permission.into(),
        }
    }

    pub fn unsupported(platform: impl Into<String>) -> Self {
        Self::Unsupported {
            platform: platform.into(),
        }
    }
}

#[derive(Debug, Clone, Serialize)]
pub struct InfoItem {
    pub id: String,
    pub section: String,
    pub label: String,
    pub value: FieldValue,
    /// True when the value identifies the device or its build. The UI masks
    /// these unless the user reveals them, and copies them masked.
    #[serde(default)]
    pub sensitive: bool,
}

impl InfoItem {
    pub fn new(section: &str, id: &str, label: &str, value: FieldValue) -> Self {
        Self {
            id: id.to_owned(),
            section: section.to_owned(),
            label: label.to_owned(),
            value,
            sensitive: false,
        }
    }

    /// Android identifiers are the only sensitive values today, so desktop and
    /// web builds compile this constructor without calling it.
    #[cfg_attr(not(target_os = "android"), allow(dead_code))]
    pub fn sensitive(section: &str, id: &str, label: &str, value: FieldValue) -> Self {
        Self {
            sensitive: true,
            ..Self::new(section, id, label, value)
        }
    }
}

#[derive(Debug, Clone, Serialize)]
pub struct Metric {
    pub id: String,
    pub label: String,
    pub percent: f32,
    pub detail: String,
}

impl Metric {
    pub fn new(id: &str, label: &str, percent: f32, detail: impl Into<String>) -> Self {
        Self {
            id: id.to_owned(),
            label: label.to_owned(),
            percent: percent.clamp(0.0, 100.0),
            detail: detail.into(),
        }
    }
}

#[derive(Debug, Clone, Serialize)]
pub struct CoreSample {
    pub id: usize,
    pub usage: f32,
    pub frequency: String,
}

#[derive(Debug, Clone, Serialize)]
pub struct PlatformSnapshot {
    pub os: String,
    pub arch: String,
    pub version: String,
    pub host: String,
}

#[derive(Debug, Clone, Serialize)]
pub struct Snapshot {
    pub platform: PlatformSnapshot,
    pub items: Vec<InfoItem>,
    pub metrics: Vec<Metric>,
}

#[derive(Debug, Clone, Serialize)]
pub struct LiveSnapshot {
    pub metrics: Vec<Metric>,
    pub cores: Vec<CoreSample>,
    pub history: Vec<u32>,
    pub timestamp: u64,
}

pub fn capabilities_json() -> String {
    serde_json::json!({
        "version": env!("CARGO_PKG_VERSION"),
        "platform": std::env::consts::OS,
        "arch": std::env::consts::ARCH,
        "sections": ["device", "identifiers", "display", "soc", "power", "camera", "sensors", "apps"],
        "live": true,
        "native": true,
    })
    .to_string()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn fields_serialize_as_the_tsx_union() {
        let available = serde_json::to_string(&FieldValue::available("Pixel")).unwrap();
        assert_eq!(available, r#"{"state":"available","value":"Pixel"}"#);

        let unavailable = serde_json::to_string(&FieldValue::unavailable("restricted")).unwrap();
        assert_eq!(
            unavailable,
            r#"{"state":"unavailable","reason":"restricted"}"#
        );

        let denied = serde_json::to_string(&FieldValue::denied("camera")).unwrap();
        assert_eq!(denied, r#"{"state":"denied","permission":"camera"}"#);
    }

    #[test]
    fn identifiers_are_marked_sensitive() {
        let item = InfoItem::sensitive(
            "identifiers",
            "android-id",
            "Android ID",
            FieldValue::available("abc"),
        );
        let json = serde_json::to_string(&item).unwrap();
        assert!(json.contains(r#""sensitive":true"#));

        let ordinary = InfoItem::new("device", "model", "Model", FieldValue::available("Pixel"));
        assert!(!ordinary.sensitive);
    }
}
