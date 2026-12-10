//! Android reads through JNI. NSH sets the process's `JavaVM` and application
//! `Context` before the app runs (`ndk-context`), so the collector attaches the
//! current thread and asks the platform's own managers.
//!
//! The fields here are ordinary public Android APIs. OEM restrictions still
//! vary, so every read that fails becomes an explicit unavailable value.

use jni::objects::{JClass, JObject, JObjectArray, JString, JValue};
use jni::{JNIEnv, JavaVM};
use ndk_context::android_context;

use crate::model::{FieldValue, InfoItem};
use crate::native::format_bytes;

type Result<T> = std::result::Result<T, String>;

pub fn items() -> Vec<InfoItem> {
    match collect_items() {
        Ok(items) => items,
        Err(error) => vec![InfoItem::new(
            "device",
            "android",
            "Android APIs",
            FieldValue::unavailable(error),
        )],
    }
}

pub fn battery() -> FieldValue {
    match with_env(battery_summary) {
        Ok(summary) => FieldValue::available(summary),
        Err(error) => FieldValue::unavailable(error),
    }
}

fn battery_summary<'a>(env: &mut JNIEnv<'a>, context: &JObject<'a>) -> Result<String> {
    battery_info(env, context).map(|info| info.summary)
}

fn collect_items() -> Result<Vec<InfoItem>> {
    with_env(collect_items_inner)
}

fn collect_items_inner<'a>(env: &mut JNIEnv<'a>, context: &JObject<'a>) -> Result<Vec<InfoItem>> {
    let mut items = Vec::new();
    build_items(env, &mut items)?;
    identifier_items(env, context, &mut items);
    runtime_items(env, &mut items)?;
    memory_items(env, context, &mut items)?;
    battery_items(env, context, &mut items);
    network_items(env, context, &mut items)?;
    display_items(env, context, &mut items)?;
    camera_items(env, context, &mut items)?;
    sensor_items(env, context, &mut items)?;
    Ok(items)
}

fn with_env<T>(f: impl for<'a> FnOnce(&mut JNIEnv<'a>, &JObject<'a>) -> Result<T>) -> Result<T> {
    let context = android_context();
    // SAFETY: NSH sets the process's JavaVM once and keeps it alive.
    let vm = unsafe { JavaVM::from_raw(context.vm().cast()) }.map_err(err)?;
    let mut env = vm.attach_current_thread().map_err(err)?;
    // SAFETY: NSH keeps this global reference to the application Context alive.
    let app = unsafe { JObject::from_raw(context.context().cast()) };
    f(&mut env, &app)
}

fn err(error: jni::errors::Error) -> String {
    error.to_string()
}

fn service<'a>(env: &mut JNIEnv<'a>, context: &JObject<'a>, name: &str) -> Result<JObject<'a>> {
    let name = env.new_string(name).map_err(err)?;
    env.call_method(
        context,
        "getSystemService",
        "(Ljava/lang/String;)Ljava/lang/Object;",
        &[JValue::Object(&name)],
    )
    .map_err(err)?
    .l()
    .map_err(err)
}

fn static_string(env: &mut JNIEnv<'_>, class: &JClass<'_>, name: &str) -> Option<String> {
    let value = env
        .get_static_field(class, name, "Ljava/lang/String;")
        .ok()?
        .l()
        .ok()?;
    if value.is_null() {
        return None;
    }
    env.get_string(&value.into())
        .ok()
        .map(|value| value.to_string_lossy().into_owned())
}

fn static_int(env: &mut JNIEnv<'_>, class: &JClass<'_>, name: &str) -> Option<i32> {
    env.get_static_field(class, name, "I").ok()?.i().ok()
}

fn object_string(env: &mut JNIEnv<'_>, object: &JObject<'_>, method: &str) -> Option<String> {
    let value = env
        .call_method(object, method, "()Ljava/lang/String;", &[])
        .ok()?
        .l()
        .ok()?;
    if value.is_null() {
        return None;
    }
    env.get_string(&value.into())
        .ok()
        .map(|value| value.to_string_lossy().into_owned())
}

fn int_extra(env: &mut JNIEnv<'_>, intent: &JObject<'_>, key: &str, default: i32) -> i32 {
    let Ok(key) = env.new_string(key) else {
        return default;
    };
    env.call_method(
        intent,
        "getIntExtra",
        "(Ljava/lang/String;I)I",
        &[JValue::Object(&key), JValue::Int(default)],
    )
    .ok()
    .and_then(|value| value.i().ok())
    .unwrap_or(default)
}

fn string_extra(env: &mut JNIEnv<'_>, intent: &JObject<'_>, key: &str) -> Option<String> {
    let key = env.new_string(key).ok()?;
    let value = env
        .call_method(
            intent,
            "getStringExtra",
            "(Ljava/lang/String;)Ljava/lang/String;",
            &[JValue::Object(&key)],
        )
        .ok()?
        .l()
        .ok()?;
    if value.is_null() {
        return None;
    }
    env.get_string(&value.into())
        .ok()
        .map(|value| value.to_string_lossy().into_owned())
}

fn build_items(env: &mut JNIEnv<'_>, items: &mut Vec<InfoItem>) -> Result<()> {
    let build = env.find_class("android/os/Build").map_err(err)?;
    for (id, label, field) in [
        ("manufacturer", "Manufacturer", "MANUFACTURER"),
        ("brand", "Brand", "BRAND"),
        ("model", "Model", "MODEL"),
        ("device", "Device", "DEVICE"),
        ("product", "Product", "PRODUCT"),
        ("hardware", "Hardware", "HARDWARE"),
    ] {
        let value = static_string(env, &build, field)
            .map(FieldValue::available)
            .unwrap_or_else(|| FieldValue::unavailable("Android does not report this"));
        items.push(InfoItem::new("device", id, label, value));
    }

    let version = env.find_class("android/os/Build$VERSION").map_err(err)?;
    let sdk = static_int(env, &version, "SDK_INT").unwrap_or(0);
    let release = static_string(env, &version, "RELEASE").unwrap_or_else(|| "unknown".to_owned());
    let patch =
        static_string(env, &version, "SECURITY_PATCH").unwrap_or_else(|| "unknown".to_owned());
    items.push(InfoItem::new(
        "device",
        "android-version",
        "Android version",
        FieldValue::available(format!("{release} (API {sdk})")),
    ));
    items.push(InfoItem::new(
        "device",
        "security-patch",
        "Security patch",
        FieldValue::available(patch),
    ));

    if sdk >= 31 {
        for (id, label, field) in [
            ("soc-manufacturer", "SoC vendor", "SOC_MANUFACTURER"),
            ("soc-model", "SoC model", "SOC_MODEL"),
        ] {
            if let Some(value) = static_string(env, &build, field) {
                items.push(InfoItem::new(
                    "soc",
                    id,
                    label,
                    FieldValue::available(value),
                ));
            }
        }
    }

    Ok(())
}

/// Device identifiers. All of them are marked sensitive: the UI masks them,
/// and a copy of the details list carries the masked form.
fn identifier_items<'a>(env: &mut JNIEnv<'a>, context: &JObject<'a>, items: &mut Vec<InfoItem>) {
    items.push(match android_id(env, context) {
        Some(value) => InfoItem::sensitive(
            "identifiers",
            "android-id",
            "Android ID",
            FieldValue::available(value),
        ),
        None => InfoItem::new(
            "identifiers",
            "android-id",
            "Android ID",
            FieldValue::unavailable("Android does not report an Android ID"),
        ),
    });

    if let Ok(build) = env.find_class("android/os/Build") {
        for (id, label, field) in [
            ("fingerprint", "Build fingerprint", "FINGERPRINT"),
            ("build-host", "Build host", "HOST"),
            ("build-user", "Build user", "USER"),
        ] {
            let value = static_string(env, &build, field)
                .map(FieldValue::available)
                .unwrap_or_else(|| FieldValue::unavailable("Build does not report this"));
            items.push(InfoItem::sensitive("identifiers", id, label, value));
        }
    }

    items.push(InfoItem::sensitive(
        "identifiers",
        "serial",
        "Serial number",
        serial(env),
    ));
}

/// `Settings.Secure.ANDROID_ID` is scoped to the app signing key and the user,
/// so a normal app reads it without a permission. OEM ROMs may still return
/// null; that becomes an explicit unavailable value, not an empty string.
fn android_id<'a>(env: &mut JNIEnv<'a>, context: &JObject<'a>) -> Option<String> {
    let resolver = match env.call_method(
        context,
        "getContentResolver",
        "()Landroid/content/ContentResolver;",
        &[],
    ) {
        Ok(value) => value.l().ok()?,
        Err(_) => {
            clear_exception(env);
            return None;
        }
    };
    let Ok(secure) = env.find_class("android/provider/Settings$Secure") else {
        clear_exception(env);
        return None;
    };
    let Ok(key) = env.new_string("android_id") else {
        clear_exception(env);
        return None;
    };
    let value = match env.call_static_method(
        &secure,
        "getString",
        "(Landroid/content/ContentResolver;Ljava/lang/String;)Ljava/lang/String;",
        &[JValue::Object(&resolver), JValue::Object(&key)],
    ) {
        Ok(value) => value.l().ok(),
        Err(_) => {
            clear_exception(env);
            None
        }
    }?;
    if value.is_null() {
        clear_exception(env);
        return None;
    }
    env.get_string(&value.into())
        .ok()
        .map(|text| text.to_string_lossy().into_owned())
}

/// `Build.getSerial()` needs a privileged permission, so a normal app gets a
/// `SecurityException`. The pending exception must be cleared, otherwise every
/// later JNI call on this thread fails.
fn serial(env: &mut JNIEnv<'_>) -> FieldValue {
    let Ok(build) = env.find_class("android/os/Build") else {
        return FieldValue::unavailable("Build is not readable");
    };
    let value = match env.call_static_method(&build, "getSerial", "()Ljava/lang/String;", &[]) {
        Ok(value) => value.l().ok().filter(|object| !object.is_null()),
        Err(_) => {
            clear_exception(env);
            None
        }
    };
    let Some(object) = value else {
        return FieldValue::unavailable("Restricted by Android on this device");
    };
    // The JString has to be a local binding: `get_string` borrows it.
    let text = JString::from(object);
    match env.get_string(&text) {
        Ok(text) => FieldValue::available(text.to_string_lossy().into_owned()),
        Err(_) => {
            clear_exception(env);
            FieldValue::unavailable("Restricted by Android on this device")
        }
    }
}

fn clear_exception(env: &mut JNIEnv<'_>) {
    if env.exception_check().unwrap_or(false) {
        let _ = env.exception_clear();
    }
}

fn runtime_items(env: &mut JNIEnv<'_>, items: &mut Vec<InfoItem>) -> Result<()> {
    let runtime_class = env.find_class("java/lang/Runtime").map_err(err)?;
    let runtime = env
        .call_static_method(&runtime_class, "getRuntime", "()Ljava/lang/Runtime;", &[])
        .map_err(err)?
        .l()
        .map_err(err)?;
    let processors = env
        .call_method(&runtime, "availableProcessors", "()I", &[])
        .map_err(err)?
        .i()
        .map_err(err)?;
    items.push(InfoItem::new(
        "soc",
        "android-cores",
        "Logical cores",
        FieldValue::available(processors.to_string()),
    ));
    Ok(())
}

fn memory_items<'a>(
    env: &mut JNIEnv<'a>,
    context: &JObject<'a>,
    items: &mut Vec<InfoItem>,
) -> Result<()> {
    let activity = service(env, context, "activity")?;
    let memory = env
        .new_object("android/app/ActivityManager$MemoryInfo", "()V", &[])
        .map_err(err)?;
    env.call_method(
        &activity,
        "getMemoryInfo",
        "(Landroid/app/ActivityManager$MemoryInfo;)V",
        &[JValue::Object(&memory)],
    )
    .map_err(err)?;
    let total = env
        .get_field(&memory, "totalMem", "J")
        .map_err(err)?
        .j()
        .map_err(err)?;
    let available = env
        .get_field(&memory, "availMem", "J")
        .map_err(err)?
        .j()
        .map_err(err)?;
    let used = total.saturating_sub(available).max(0) as u64;
    items.push(InfoItem::new(
        "soc",
        "android-memory",
        "Memory (Android)",
        FieldValue::available(format!(
            "{} / {}",
            format_bytes(used),
            format_bytes(total.max(0) as u64)
        )),
    ));
    Ok(())
}

struct BatteryInfo {
    summary: String,
    percent: Option<i32>,
    status: &'static str,
    health: &'static str,
    temperature: i32,
    voltage: i32,
    technology: Option<String>,
    plugged: &'static str,
}

fn battery_info<'a>(env: &mut JNIEnv<'a>, context: &JObject<'a>) -> Result<BatteryInfo> {
    let action = env
        .new_string("android.intent.action.BATTERY_CHANGED")
        .map_err(err)?;
    let filter = env
        .new_object(
            "android/content/IntentFilter",
            "(Ljava/lang/String;)V",
            &[JValue::Object(&action)],
        )
        .map_err(err)?;
    let intent = env
        .call_method(
            context,
            "registerReceiver",
            "(Landroid/content/BroadcastReceiver;Landroid/content/IntentFilter;)Landroid/content/Intent;",
            &[JValue::Object(&JObject::null()), JValue::Object(&filter)],
        )
        .map_err(err)?
        .l()
        .map_err(err)?;
    if intent.is_null() {
        return Err("The battery broadcast is unavailable".to_owned());
    }

    let level = int_extra(env, &intent, "level", -1);
    let scale = int_extra(env, &intent, "scale", -1);
    let status_code = int_extra(env, &intent, "status", -1);
    let health_code = int_extra(env, &intent, "health", -1);
    let temperature = int_extra(env, &intent, "temperature", 0);
    let voltage = int_extra(env, &intent, "voltage", 0);
    let plugged_code = int_extra(env, &intent, "plugged", 0);
    let technology = string_extra(env, &intent, "technology");

    let percent = if level >= 0 && scale > 0 {
        Some(level * 100 / scale)
    } else {
        None
    };
    let status = match status_code {
        2 => "charging",
        3 => "discharging",
        4 => "not charging",
        5 => "full",
        1 => "unknown",
        _ => "unknown",
    };
    let health = match health_code {
        2 => "good",
        3 => "overheat",
        4 => "dead",
        5 => "over voltage",
        6 => "failure",
        7 => "cold",
        _ => "unknown",
    };
    let plugged = match plugged_code {
        1 => "AC",
        2 => "USB",
        4 => "wireless",
        8 => "dock",
        _ => "unplugged",
    };
    let summary = match percent {
        Some(percent) => format!("{percent}% · {status}"),
        None => status.to_owned(),
    };

    Ok(BatteryInfo {
        summary,
        percent,
        status,
        health,
        temperature,
        voltage,
        technology,
        plugged,
    })
}

fn battery_items<'a>(env: &mut JNIEnv<'a>, context: &JObject<'a>, items: &mut Vec<InfoItem>) {
    let Ok(info) = battery_info(env, context) else {
        items.push(InfoItem::new(
            "power",
            "battery-android",
            "Battery (Android)",
            FieldValue::unavailable("The battery broadcast is unavailable"),
        ));
        return;
    };

    if let Some(percent) = info.percent {
        items.push(InfoItem::new(
            "power",
            "battery-percent",
            "Battery level",
            FieldValue::available(format!("{percent}%")),
        ));
    }
    items.push(InfoItem::new(
        "power",
        "battery-status",
        "Battery status",
        FieldValue::available(info.status),
    ));
    items.push(InfoItem::new(
        "power",
        "battery-health",
        "Battery health",
        FieldValue::available(info.health),
    ));
    if info.temperature > 0 {
        items.push(InfoItem::new(
            "power",
            "battery-temperature",
            "Battery temperature",
            FieldValue::available(format!(
                "{:.1} °C",
                f32::from(info.temperature as i16) / 10.0
            )),
        ));
    }
    if info.voltage > 0 {
        items.push(InfoItem::new(
            "power",
            "battery-voltage",
            "Battery voltage",
            FieldValue::available(format!("{:.3} V", f32::from(info.voltage as i16) / 1000.0)),
        ));
    }
    if let Some(technology) = info.technology {
        items.push(InfoItem::new(
            "power",
            "battery-technology",
            "Battery technology",
            FieldValue::available(technology),
        ));
    }
    items.push(InfoItem::new(
        "power",
        "battery-plug",
        "Power source",
        FieldValue::available(info.plugged),
    ));
}

fn network_items<'a>(
    env: &mut JNIEnv<'a>,
    context: &JObject<'a>,
    items: &mut Vec<InfoItem>,
) -> Result<()> {
    let connectivity = service(env, context, "connectivity")?;
    let active = env
        .call_method(
            &connectivity,
            "getActiveNetworkInfo",
            "()Landroid/net/NetworkInfo;",
            &[],
        )
        .map_err(err)?
        .l()
        .map_err(err)?;
    if active.is_null() {
        items.push(InfoItem::new(
            "power",
            "android-network",
            "Network (Android)",
            FieldValue::unavailable("No active network"),
        ));
        return Ok(());
    }
    let kind = object_string(env, &active, "getTypeName").unwrap_or_else(|| "unknown".to_owned());
    let connected = env
        .call_method(&active, "isConnected", "()Z", &[])
        .map_err(err)?
        .z()
        .unwrap_or(false);
    items.push(InfoItem::new(
        "power",
        "android-network",
        "Network (Android)",
        FieldValue::available(format!(
            "{kind}{}",
            if connected { "" } else { " · disconnected" }
        )),
    ));
    Ok(())
}

fn display_items<'a>(
    env: &mut JNIEnv<'a>,
    context: &JObject<'a>,
    items: &mut Vec<InfoItem>,
) -> Result<()> {
    let manager = service(env, context, "display")?;
    let display = env
        .call_method(
            &manager,
            "getDisplay",
            "(I)Landroid/view/Display;",
            &[JValue::Int(0)],
        )
        .map_err(err)?
        .l()
        .map_err(err)?;
    if !display.is_null() {
        if let Ok(mode) = env
            .call_method(&display, "getMode", "()Landroid/view/Display$Mode;", &[])
            .map_err(err)
            .and_then(|value| value.l().map_err(err))
        {
            let width = env
                .call_method(&mode, "getPhysicalWidth", "()I", &[])
                .ok()
                .and_then(|value| value.i().ok())
                .unwrap_or(0);
            let height = env
                .call_method(&mode, "getPhysicalHeight", "()I", &[])
                .ok()
                .and_then(|value| value.i().ok())
                .unwrap_or(0);
            let refresh = env
                .call_method(&mode, "getRefreshRate", "()F", &[])
                .ok()
                .and_then(|value| value.f().ok())
                .unwrap_or(0.0);
            items.push(InfoItem::new(
                "display",
                "android-resolution",
                "Resolution",
                FieldValue::available(format!("{width} × {height}")),
            ));
            items.push(InfoItem::new(
                "display",
                "android-refresh",
                "Refresh rate",
                FieldValue::available(format!("{refresh:.1} Hz")),
            ));
        }
    }

    let resources = env
        .call_method(
            context,
            "getResources",
            "()Landroid/content/res/Resources;",
            &[],
        )
        .map_err(err)?
        .l()
        .map_err(err)?;
    let metrics = env
        .call_method(
            &resources,
            "getDisplayMetrics",
            "()Landroid/util/DisplayMetrics;",
            &[],
        )
        .map_err(err)?
        .l()
        .map_err(err)?;
    let density = env
        .get_field(&metrics, "densityDpi", "I")
        .map_err(err)?
        .i()
        .unwrap_or(0);
    items.push(InfoItem::new(
        "display",
        "android-density",
        "Density",
        FieldValue::available(format!("{density} dpi")),
    ));
    Ok(())
}

fn camera_items<'a>(
    env: &mut JNIEnv<'a>,
    context: &JObject<'a>,
    items: &mut Vec<InfoItem>,
) -> Result<()> {
    let camera = service(env, context, "camera")?;
    let ids = env
        .call_method(&camera, "getCameraIdList", "()[Ljava/lang/String;", &[])
        .map_err(err)?
        .l()
        .map_err(err)?;
    let ids = JObjectArray::from(ids);
    let count = env.get_array_length(&ids).map_err(err)?;
    items.push(InfoItem::new(
        "camera",
        "android-camera-count",
        "Camera count",
        FieldValue::available(count.to_string()),
    ));
    Ok(())
}

fn sensor_items<'a>(
    env: &mut JNIEnv<'a>,
    context: &JObject<'a>,
    items: &mut Vec<InfoItem>,
) -> Result<()> {
    let sensors = service(env, context, "sensor")?;
    let list = env
        .call_method(
            &sensors,
            "getSensorList",
            "(I)Ljava/util/List;",
            &[JValue::Int(-1)],
        )
        .map_err(err)?
        .l()
        .map_err(err)?;
    let size = env
        .call_method(&list, "size", "()I", &[])
        .map_err(err)?
        .i()
        .unwrap_or(0);
    let mut names = Vec::new();
    for index in 0..size.min(64) {
        let sensor = env
            .call_method(&list, "get", "(I)Ljava/lang/Object;", &[JValue::Int(index)])
            .map_err(err)?
            .l()
            .map_err(err)?;
        if let Some(name) = object_string(env, &sensor, "getName") {
            names.push(name);
        }
    }
    items.push(InfoItem::new(
        "sensors",
        "android-sensor-count",
        "Sensor count",
        FieldValue::available(size.to_string()),
    ));
    if !names.is_empty() {
        items.push(InfoItem::new(
            "sensors",
            "android-sensor-names",
            "Sensors",
            FieldValue::available(names.join(", ")),
        ));
    }
    Ok(())
}
