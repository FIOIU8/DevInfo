//! The app's Rust collector, imported from TSX as `devinfo-native`.
//!
//! The TSX side owns presentation and formatting; this crate owns the parts
//! that need the operating system: `/proc`, `/sys`, Win32, and later Android's
//! JNI APIs. Every value crosses the boundary as JSON with an explicit
//! availability state, so a platform that cannot answer says so instead of
//! reporting a fake zero.

mod model;

#[cfg(target_os = "android")]
mod android;

#[cfg(not(target_arch = "wasm32"))]
mod native;
#[cfg(not(target_arch = "wasm32"))]
use native as collector;

#[cfg(target_arch = "wasm32")]
mod web;
#[cfg(target_arch = "wasm32")]
use web as collector;

use nsh_core::prelude::*;

/// The platform collector exported to TSX.
#[module]
pub struct DeviceInfoNative;

#[module]
impl DeviceInfoNative {
    /// What this build can collect, as a JSON object.
    pub fn capabilities() -> String {
        model::capabilities_json()
    }

    /// A JSON snapshot of one section: `all` or a section id.
    pub async fn snapshot(section: String) -> Result<String, String> {
        let snapshot = blocking(move || collector::snapshot(&section))
            .await
            .map_err(|error| error.to_string())?;
        serde_json::to_string(&snapshot).map_err(|error| error.to_string())
    }

    /// One JSON sample of the live metrics.
    pub async fn live() -> Result<String, String> {
        let sample = blocking(collector::live)
            .await
            .map_err(|error| error.to_string())?;
        serde_json::to_string(&sample).map_err(|error| error.to_string())
    }
}

#[native_module("devinfo-native")]
fn register(registry: &mut Registry) {
    registry.module::<DeviceInfoNative>();
}
