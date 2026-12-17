/*
 * Copyright (C) 2026 FIOIU8
 *
 * SPDX-License-Identifier: MIT
 */

package com.fioiu8.devinfo.data
import com.fioiu8.devinfo.data.R

import android.app.ActivityManager
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.display.DisplayManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.nfc.NfcAdapter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.Settings
import android.telephony.TelephonyManager
import android.view.Display
import android.util.Size
import com.fioiu8.devinfo.data.BuildConfig
import com.fioiu8.devinfo.data.identifiers.IdentifierProvider
import com.fioiu8.devinfo.data.identifiers.NoopIdentifierProvider
import com.fioiu8.devinfo.core.model.CpuCoreMetric
import com.fioiu8.devinfo.core.model.CpuUsageReading
import com.fioiu8.devinfo.core.root.ROOT_AUTHORIZATION_TIMEOUT_MS
import com.fioiu8.devinfo.core.root.RootAccess
import com.fioiu8.devinfo.core.model.SecuritySnapshot
import com.fioiu8.devinfo.core.model.CameraHardwareInfo
import com.fioiu8.devinfo.core.model.HardwareDetailsSnapshot
import com.fioiu8.devinfo.core.model.SensorHardwareInfo
import com.fioiu8.devinfo.core.model.DeviceInfoItem
import com.fioiu8.devinfo.core.model.InfoCategory
import java.util.Currency
import java.io.File
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private inline fun safeGet(
    default: String,
    key: String = "unknown",
    block: () -> String,
): String {
    return try {
        block()
    } catch (e: Exception) {
        if (BuildConfig.DEBUG) {
            android.util.Log.w("DeviceInfoCollector", "Failed to collect $key", e)
        }
        default
    }
}

class DeviceInfoCollector(
    private val context: Context,
    private val identifierProvider: IdentifierProvider = NoopIdentifierProvider,
) {
    private val cpuMetricsCollector = CpuMetricsCollector()
    private val locale: Locale = context.resources.configuration.locales[0]

    // 写于 Default/IO 线程（loadDeviceInfo），读于主线程（appVersionName 懒加载）
    @Volatile private var cachedVersionName: String? = null
    @Volatile private var cachedVersionCode: Long? = null

    fun getAppVersionName(): String {
        if (cachedVersionName == null) cachePackageInfo()
        return cachedVersionName ?: "1.0.0"
    }

    fun getAppVersionCode(): Long {
        if (cachedVersionCode == null) cachePackageInfo()
        return cachedVersionCode ?: 1
    }

    private fun cachePackageInfo() {
        try {
            val p = context.packageManager.getPackageInfo(context.packageName, 0)
            cachedVersionName = p.versionName ?: "1.0.0"
            cachedVersionCode = p.longVersionCode
        } catch (_: Exception) {
            cachedVersionName = "1.0.0"
            cachedVersionCode = 1
        }
    }

    /**
     * 一次采集内的共享资源。
     *
     * 电池广播、内存信息、网络能力、包信息、相机/传感器清单与存储容量这些
     * binder/IPC 调用代价较高；整次刷新（概览、字段列表、硬件详情三个并行任务）
     * 只获取一次，既避免重复开销，也保证同一时间点的快照一致性。
     */
    class CollectionSession internal constructor(
        internal val batteryIntent: Intent?,
        internal val memoryInfo: ActivityManager.MemoryInfo,
        internal val connectivityManager: ConnectivityManager?,
        internal val networkCapabilities: NetworkCapabilities?,
        internal val packageInfo: PackageInfo?,
        internal val cameraIds: List<String>?,
        internal val sensorList: List<Sensor>?,
        internal val installedPackageCount: Int?,
        internal val externalStorageTotalBytes: Long?,
        internal val externalStorageFreeBytes: Long?,
        internal val dataStorageTotalBytes: Long?,
        internal val dataStorageFreeBytes: Long?,
    )

    /** 构建一次刷新共享的采集会话；包含阻塞调用，必须在 IO 线程执行。 */
    fun newCollectionSession(): CollectionSession {
        // 粘性广播：registerReceiver(null, filter) 返回最近一次系统广播，本次采集内的
        // 所有电池字段都从这份快照读取，后续广播更新不影响本次采集（符合预期）。
        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val memoryInfo = ActivityManager.MemoryInfo().also {
            runCatching {
                (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(it)
            }
        }
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val networkCapabilities = runCatching {
            connectivityManager?.activeNetwork?.let { connectivityManager.getNetworkCapabilities(it) }
        }.getOrNull()
        val packageInfo = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0)
        }.getOrNull()
        val cameraIds = runCatching {
            (context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager)?.cameraIdList?.toList()
        }.getOrNull()
        val sensorList = runCatching {
            (context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager)
                ?.getSensorList(Sensor.TYPE_ALL)
        }.getOrNull()
        val installedPackageCount = runCatching {
            // minSdk 33：直接使用带 PackageInfoFlags 的版本。
            context.packageManager
                .getInstalledPackages(PackageManager.PackageInfoFlags.of(0)).size
        }.getOrNull()
        val externalDir = Environment.getExternalStorageDirectory()
        val dataDir = Environment.getDataDirectory()
        return CollectionSession(
            batteryIntent = batteryIntent,
            memoryInfo = memoryInfo,
            connectivityManager = connectivityManager,
            networkCapabilities = networkCapabilities,
            packageInfo = packageInfo,
            cameraIds = cameraIds,
            sensorList = sensorList,
            installedPackageCount = installedPackageCount,
            externalStorageTotalBytes = runCatching { externalDir.totalSpace }.getOrNull(),
            externalStorageFreeBytes = runCatching { externalDir.freeSpace }.getOrNull(),
            dataStorageTotalBytes = runCatching { dataDir.totalSpace }.getOrNull(),
            dataStorageFreeBytes = runCatching { dataDir.freeSpace }.getOrNull(),
        )
    }

    suspend fun collectDeviceInfo(): List<DeviceInfoItem> = withContext(Dispatchers.IO) {
        val session = newCollectionSession()
        identifierInfoItems() + infoItemSuppliers(session).mapNotNull { supplier ->
            try {
                supplier()
            } catch (_: Exception) {
                null
            }
        }
    }

    /** Reads camera characteristics and the static sensor inventory without opening the camera. */
    suspend fun collectHardwareDetails(): HardwareDetailsSnapshot = withContext(Dispatchers.IO) {
        collectHardwareDetails(newCollectionSession())
    }

    suspend fun collectHardwareDetails(session: CollectionSession): HardwareDetailsSnapshot =
        withContext(Dispatchers.IO) {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            val cameraIds = session.cameraIds
            val cameras = cameraIds.orEmpty().map { id ->
                val characteristics = try {
                    cameraManager?.getCameraCharacteristics(id)
                } catch (_: Exception) {
                    null
                }
                val pixelArray: Size? = characteristics?.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
                val physicalSize = characteristics?.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
                CameraHardwareInfo(
                    id = id,
                    characteristicsAvailable = characteristics != null,
                    lensFacing = characteristics?.get(CameraCharacteristics.LENS_FACING),
                    focalLengthsMm = characteristics
                        ?.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                        ?.toList()
                        .orEmpty(),
                    physicalWidthMm = physicalSize?.width,
                    physicalHeightMm = physicalSize?.height,
                    pixelWidth = pixelArray?.width,
                    pixelHeight = pixelArray?.height,
                    sensorOrientationDegrees = characteristics?.get(CameraCharacteristics.SENSOR_ORIENTATION)
                )
            }
            val sensorList = session.sensorList
            val sensors = sensorList.orEmpty()
                .map { sensor ->
                    SensorHardwareInfo(
                        name = sensor.name,
                        vendor = sensor.vendor,
                        type = sensor.type,
                        typeName = sensor.stringType,
                        maxRange = sensor.maximumRange.takeIf { it.isFinite() },
                        resolution = sensor.resolution.takeIf { it.isFinite() },
                        powerMilliAmps = sensor.power.takeIf { it.isFinite() },
                        minDelayMicros = sensor.minDelay.takeIf { it >= 0 }
                    )
                }
            HardwareDetailsSnapshot(
                cameras = cameras,
                sensors = sensors,
                cameraAccessAvailable = cameraIds != null,
                sensorAccessAvailable = sensorList != null
            )
        }

    /** Reads one item at a time so the UI can publish successful results in source order. */
    suspend fun collectDeviceInfo(onItem: suspend (DeviceInfoItem) -> Unit) = withContext(Dispatchers.IO) {
        collectDeviceInfo(newCollectionSession(), onItem)
    }

    suspend fun collectDeviceInfo(
        session: CollectionSession,
        onItem: suspend (DeviceInfoItem) -> Unit,
    ) = withContext(Dispatchers.IO) {
        infoItemSuppliers(session).forEach { supplier ->
            val item = try {
                supplier()
            } catch (_: Exception) {
                null
            }
            item?.let { onItem(it) }
        }
        // 标识符读取可能等待厂商服务；放在常规字段之后，避免拖慢首屏。
        identifierInfoItems().forEach { onItem(it) }
    }

    /**
     * OAID/AAID 即使在当前设备不可用也保留行，用明确的“不可用”文案代替空白，
     * 避免用户误以为数据为 0 或读取失败。读取在 IO 线程完成并带超时。
     */
    private suspend fun identifierInfoItems(): List<DeviceInfoItem> {
        val snapshot = identifierProvider.read()
        return listOf(
            DeviceInfoItem(
                key = context.resources.getResourceEntryName(R.string.device_oaid),
                keyResId = R.string.device_oaid,
                value = snapshot.oaid ?: context.getString(R.string.status_unavailable),
                category = InfoCategory.IDENTIFIERS,
            ),
            DeviceInfoItem(
                key = context.resources.getResourceEntryName(R.string.device_aaid),
                keyResId = R.string.device_aaid,
                value = snapshot.aaid ?: context.getString(R.string.status_unavailable),
                category = InfoCategory.IDENTIFIERS,
            ),
        )
    }

    private fun infoItemSuppliers(session: CollectionSession): List<() -> DeviceInfoItem?> = buildList {
        addAll(identifierInfoItemSuppliers())
        addAll(deviceInfoItemSuppliers())
        addAll(systemInfoItemSuppliers(session))
        addAll(localeInfoItemSuppliers())
        addAll(displayInfoItemSuppliers())
        addAll(storageInfoItemSuppliers(session))
        addAll(batteryInfoItemSuppliers(session))
        addAll(networkInfoItemSuppliers(session))
        addAll(appInfoItemSuppliers(session))
    }

    private fun identifierInfoItemSuppliers(): List<() -> DeviceInfoItem?> = listOf(
        { infoItem(R.string.device_android_id, getAndroidIdSafe(), InfoCategory.IDENTIFIERS) },
        { infoItem(R.string.device_serial, getSerialNumberSafe(), InfoCategory.IDENTIFIERS) }
    )

    private fun deviceInfoItemSuppliers(): List<() -> DeviceInfoItem?> = listOf(
        { infoItem(R.string.device_brand, Build.BRAND, InfoCategory.DEVICE) },
        { infoItem(R.string.device_manufacturer, Build.MANUFACTURER, InfoCategory.DEVICE) },
        { infoItem(R.string.device_model, Build.MODEL, InfoCategory.DEVICE) },
        { infoItem(R.string.device_product, Build.PRODUCT, InfoCategory.DEVICE) },
        { infoItem(R.string.device_device, Build.DEVICE, InfoCategory.DEVICE) },
        { infoItem(R.string.device_board, Build.BOARD, InfoCategory.DEVICE) },
        { infoItem(R.string.device_hardware, Build.HARDWARE, InfoCategory.DEVICE) },
        { infoItem(R.string.device_bootloader, Build.BOOTLOADER, InfoCategory.DEVICE) },
        { infoItem(R.string.device_build_id, Build.ID, InfoCategory.DEVICE) },
        { infoItem(R.string.device_tags, Build.TAGS, InfoCategory.DEVICE) },
        { infoItem(R.string.device_time, Build.TIME.toString(), InfoCategory.DEVICE) },
        { infoItem(R.string.device_type, Build.TYPE, InfoCategory.DEVICE) },
        { infoItem(R.string.device_build_display, Build.DISPLAY, InfoCategory.DEVICE) },
        { infoItem(R.string.device_incremental, Build.VERSION.INCREMENTAL, InfoCategory.DEVICE) },
        { infoItem(R.string.device_fingerprint, Build.FINGERPRINT, InfoCategory.DEVICE) },
        { infoItem(R.string.device_host, Build.HOST, InfoCategory.DEVICE) },
        { infoItem(R.string.device_user, Build.USER, InfoCategory.DEVICE) },
        { infoItem(R.string.device_soc_manufacturer, getSocManufacturer(), InfoCategory.DEVICE) },
        { infoItem(R.string.device_soc_model, getSocModel(), InfoCategory.DEVICE) }
    )

    private fun systemInfoItemSuppliers(session: CollectionSession): List<() -> DeviceInfoItem?> = listOf(
        { infoItem(R.string.system_cpu_arch, Build.SUPPORTED_ABIS.joinToString(), InfoCategory.SYSTEM) },
        { infoItem(R.string.system_cpu_cores, Runtime.getRuntime().availableProcessors().toString(), InfoCategory.SYSTEM) },
        { infoItem(R.string.system_sdk_version, Build.VERSION.SDK_INT.toString(), InfoCategory.SYSTEM) },
        { infoItem(R.string.system_android_version, Build.VERSION.RELEASE, InfoCategory.SYSTEM) },
        { infoItem(R.string.system_security_patch, safeGet(statusUnknown) { Build.VERSION.SECURITY_PATCH }, InfoCategory.SYSTEM) },
        { infoItem(R.string.system_baseband, safeGet(statusUnknown) { Build.getRadioVersion() }, InfoCategory.SYSTEM) },
        { infoItem(R.string.system_uptime, getUptime(), InfoCategory.SYSTEM) },
        { infoItem(R.string.system_kernel, safeGet(statusUnknown) { System.getProperty("os.version") ?: statusUnknown }, InfoCategory.SYSTEM) },
        { infoItem(R.string.system_abis_32, Build.SUPPORTED_32_BIT_ABIS.joinToString(), InfoCategory.SYSTEM) },
        { infoItem(R.string.system_abis_64, Build.SUPPORTED_64_BIT_ABIS.joinToString(), InfoCategory.SYSTEM) },
        { infoItem(R.string.system_features, getDeviceFeatures(), InfoCategory.SYSTEM) },
        { infoItem(R.string.system_java_vm, getJavaVmVersion(), InfoCategory.SYSTEM) },
        { infoItem(R.string.system_opengl_version, getOpenGlVersion(), InfoCategory.SYSTEM) },
        { infoItem(R.string.system_google_play_services, getGooglePlayServicesVersion(), InfoCategory.SYSTEM) },
        { infoItem(R.string.system_treble, getTrebleSupport(), InfoCategory.SYSTEM) },
        { infoItem(R.string.system_sensor_count, getSensorCount(session.sensorList), InfoCategory.SYSTEM) },
        { infoItem(R.string.system_boot_time, getBootTime(), InfoCategory.SYSTEM) },
        { infoItem(R.string.system_usb_debugging, getUsbDebuggingState(), InfoCategory.SYSTEM) },
        { infoItem(R.string.system_lock_screen, getLockScreenState(), InfoCategory.SYSTEM) }
    )

    private fun localeInfoItemSuppliers(): List<() -> DeviceInfoItem?> = listOf(
        { infoItem(R.string.locale_language, locale.language, InfoCategory.LOCALE) },
        { infoItem(R.string.locale_country, locale.country, InfoCategory.LOCALE) },
        { infoItem(R.string.locale_timezone, TimeZone.getDefault().id, InfoCategory.LOCALE) },
        { infoItem(R.string.locale_display_name, locale.displayName, InfoCategory.LOCALE) },
        { infoItem(R.string.locale_tag, locale.toLanguageTag(), InfoCategory.LOCALE) },
        { infoItem(R.string.locale_timezone_offset, getTimezoneOffset(), InfoCategory.LOCALE) },
        { infoItem(R.string.locale_currency, getLocaleCurrency(), InfoCategory.LOCALE) },
        { infoItem(R.string.locale_system_locales, getSystemLocales(), InfoCategory.LOCALE) },
        { infoItem(R.string.locale_24_hour, get24HourFormat(), InfoCategory.LOCALE) }
    )

    private fun displayInfoItemSuppliers(): List<() -> DeviceInfoItem?> = listOf(
        { infoItem(R.string.display_dpi, context.resources.displayMetrics.densityDpi.toString(), InfoCategory.DISPLAY) },
        { infoItem(R.string.display_density, formatDensity(), InfoCategory.DISPLAY) },
        { infoItem(R.string.display_width, context.resources.displayMetrics.widthPixels.toString(), InfoCategory.DISPLAY) },
        { infoItem(R.string.display_height, context.resources.displayMetrics.heightPixels.toString(), InfoCategory.DISPLAY) },
        { infoItem(R.string.display_size, getDisplaySize(), InfoCategory.DISPLAY) },
        { infoItem(R.string.display_refresh_rate, getRefreshRate(), InfoCategory.DISPLAY) },
        { infoItem(R.string.display_font_scale, context.resources.configuration.fontScale.toString(), InfoCategory.DISPLAY) },
        { infoItem(R.string.display_orientation, getOrientation(), InfoCategory.DISPLAY) },
        { infoItem(R.string.display_dark_mode, getDarkModeState(), InfoCategory.DISPLAY) },
        { infoItem(R.string.display_hdr, getHdrSupport(), InfoCategory.DISPLAY) },
        { infoItem(R.string.display_wide_color_gamut, getWideColorGamutSupport(), InfoCategory.DISPLAY) },
        { infoItem(R.string.display_brightness, getScreenBrightness(), InfoCategory.DISPLAY) },
        { infoItem(R.string.display_timeout, getScreenTimeout(), InfoCategory.DISPLAY) },
        { infoItem(R.string.display_supported_refresh_rates, getSupportedRefreshRates(), InfoCategory.DISPLAY) }
    )

    private fun storageInfoItemSuppliers(session: CollectionSession): List<() -> DeviceInfoItem?> = listOf(
        { infoItem(R.string.storage_total_ram, getTotalMemory(session.memoryInfo), InfoCategory.STORAGE) },
        { infoItem(R.string.storage_available_ram, getAvailMemory(session.memoryInfo), InfoCategory.STORAGE) },
        { infoItem(R.string.storage_low_memory, getLowMemoryState(session.memoryInfo), InfoCategory.STORAGE) },
        { infoItem(R.string.storage_memory_threshold, getMemoryThreshold(session.memoryInfo), InfoCategory.STORAGE) },
        { infoItem(R.string.storage_total, formatStorageSize(session.externalStorageTotalBytes), InfoCategory.STORAGE) },
        { infoItem(R.string.storage_available, formatStorageSize(session.externalStorageFreeBytes), InfoCategory.STORAGE) },
        { infoItem(R.string.storage_internal_total, formatStorageSize(session.dataStorageTotalBytes), InfoCategory.STORAGE) },
        { infoItem(R.string.storage_internal_available, formatStorageSize(session.dataStorageFreeBytes), InfoCategory.STORAGE) },
        { infoItem(R.string.storage_app_heap, getAppHeapLimit(), InfoCategory.STORAGE) },
        { infoItem(R.string.storage_emulated, getStorageEmulated(), InfoCategory.STORAGE) },
        { infoItem(R.string.storage_removable, getStorageRemovable(), InfoCategory.STORAGE) }
    )

    private fun batteryInfoItemSuppliers(session: CollectionSession): List<() -> DeviceInfoItem?> = listOf(
        { infoItem(R.string.battery_level_label, getBatteryLevel(session.batteryIntent), InfoCategory.BATTERY) },
        { infoItem(R.string.battery_charging_state, getBatteryCharging(session.batteryIntent), InfoCategory.BATTERY) },
        { infoItem(R.string.battery_temperature, getBatteryProperty(session.batteryIntent, BatteryManager.EXTRA_TEMPERATURE), InfoCategory.BATTERY) },
        { infoItem(R.string.battery_health, getBatteryHealth(session.batteryIntent), InfoCategory.BATTERY) },
        { infoItem(R.string.battery_voltage, getBatteryProperty(session.batteryIntent, BatteryManager.EXTRA_VOLTAGE), InfoCategory.BATTERY) },
        { infoItem(R.string.battery_technology, getBatteryTechnology(session.batteryIntent), InfoCategory.BATTERY) },
        { infoItem(R.string.battery_plug_type, getBatteryPlugType(session.batteryIntent), InfoCategory.BATTERY) },
        { infoItem(R.string.battery_current_now, getBatteryCurrentNow(), InfoCategory.BATTERY) },
        { infoItem(R.string.battery_charge_counter, getBatteryChargeCounter(), InfoCategory.BATTERY) },
        { infoItem(R.string.battery_capacity_design, getBatteryDesignCapacity(), InfoCategory.BATTERY) },
        { infoItem(R.string.battery_cycle_count, getBatteryCycleCount(session.batteryIntent), InfoCategory.BATTERY) },
        { infoItem(R.string.battery_power_save, getPowerSaveMode(), InfoCategory.BATTERY) }
    )

    private fun networkInfoItemSuppliers(session: CollectionSession): List<() -> DeviceInfoItem?> = listOf(
        { infoItem(R.string.network_nfc, if (NfcAdapter.getDefaultAdapter(context) != null) context.getString(R.string.status_supported) else context.getString(R.string.status_not_supported), InfoCategory.NETWORK) },
        { infoItem(R.string.network_camera_count, getCameraCount(session.cameraIds), InfoCategory.NETWORK) },
        { infoItem(R.string.network_bluetooth_state, getBluetoothState(), InfoCategory.NETWORK) },
        { infoItem(R.string.network_type, getNetworkType(session.networkCapabilities), InfoCategory.NETWORK) },
        { infoItem(R.string.network_operator, getNetworkOperator(), InfoCategory.NETWORK) },
        { infoItem(R.string.network_sim_state, getSimState(), InfoCategory.NETWORK) },
        { infoItem(R.string.network_sim_operator, getSimOperator(), InfoCategory.NETWORK) },
        { infoItem(R.string.network_sim_country, getSimCountry(), InfoCategory.NETWORK) },
        { infoItem(R.string.network_phone_type, getPhoneType(), InfoCategory.NETWORK) },
        { infoItem(R.string.network_wifi_enabled, getWifiEnabledState(), InfoCategory.NETWORK) },
        { infoItem(R.string.network_metered, getNetworkMetered(session.connectivityManager), InfoCategory.NETWORK) },
        { infoItem(R.string.network_vpn, getVpnState(session.networkCapabilities), InfoCategory.NETWORK) },
        { infoItem(R.string.network_airplane_mode, getAirplaneModeState(), InfoCategory.NETWORK) },
        { infoItem(R.string.network_data_roaming, getDataRoamingState(), InfoCategory.NETWORK) },
        { infoItem(R.string.network_link_speed, getNetworkLinkSpeed(session.networkCapabilities), InfoCategory.NETWORK) }
    )

    private fun appInfoItemSuppliers(session: CollectionSession): List<() -> DeviceInfoItem?> = listOf(
        { infoItem(R.string.app_package, context.packageName, InfoCategory.APP) },
        { infoItem(R.string.app_version_name, getAppVersionName(), InfoCategory.APP) },
        { infoItem(R.string.app_version_code, getAppVersionCode().toString(), InfoCategory.APP) },
        { infoItem(R.string.app_first_install, getAppFirstInstallTime(session.packageInfo), InfoCategory.APP) },
        { infoItem(R.string.app_last_update, getAppLastUpdateTime(session.packageInfo), InfoCategory.APP) },
        { infoItem(R.string.app_target_sdk, getAppTargetSdk(), InfoCategory.APP) },
        { infoItem(R.string.app_min_sdk, getAppMinSdk(), InfoCategory.APP) },
        { infoItem(R.string.app_installer, getAppInstaller(), InfoCategory.APP) },
        { infoItem(R.string.app_installed_count, formatInstalledAppCount(session.installedPackageCount), InfoCategory.APP) }
    )

    private val statusUnknown: String = context.getString(R.string.status_unknown)

    private fun getAndroidIdSafe(): String = safeGet(context.getString(R.string.status_unknown)) {
        @Suppress("HardwareIds")
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: context.getString(R.string.status_unknown)
    }

    @Suppress("MissingPermission", "HardwareIds")
    private fun getSerialNumberSafe(): String = safeGet(context.getString(R.string.status_unknown)) { Build.getSerial() }

    private fun getBluetoothState(): String = safeGet(context.getString(R.string.status_unknown)) {
        val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager
        if (bm?.adapter?.isEnabled == true) context.getString(R.string.status_enabled) else context.getString(R.string.status_disabled)
    }

    private fun getTotalMemory(mi: ActivityManager.MemoryInfo): String {
        return "${mi.totalMem / 1024 / 1024} MB"
    }

    private fun getAvailMemory(mi: ActivityManager.MemoryInfo): String {
        return "${mi.availMem / 1024 / 1024} MB"
    }

    /** 返回内存使用百分比 [0, 100] */
    fun getMemoryUsagePercent(): Float? {
        return try {
            val mi = getMemoryInfo()
            if (mi.totalMem > 0) ((mi.totalMem - mi.availMem).toFloat() / mi.totalMem * 100f) else null
        } catch (_: Exception) {
            null
        }
    }

    /** 获取 ActivityManager.MemoryInfo，抽取内存相关方法的公共逻辑 */
    private fun getMemoryInfo(): ActivityManager.MemoryInfo {
        val mi = ActivityManager.MemoryInfo()
        (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(mi)
        return mi
    }

    private fun formatStorageSize(bytes: Long?): String = safeGet(statusUnknown) {
        bytes?.let { "${it / 1024 / 1024 / 1024} GB" } ?: statusUnknown
    }

    /** 返回存储使用百分比 [0, 100] */
    fun getStorageUsagePercent(): Float? {
        return try {
            val total = Environment.getExternalStorageDirectory().totalSpace
            val free = Environment.getExternalStorageDirectory().freeSpace
            if (total > 0) ((total - free).toFloat() / total * 100f) else null
        } catch (_: Exception) {
            null
        }
    }

    fun getSecuritySnapshot(): SecuritySnapshot = SecuritySnapshot(
        securityPatch = runCatching { Build.VERSION.SECURITY_PATCH.takeIf { it.isNotBlank() } }.getOrNull(),
        lockScreenEnabled = runCatching {
            (context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager)?.isKeyguardSecure
        }.getOrNull(),
        usbDebuggingEnabled = runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED) == 1
        }.getOrNull()
    )

    fun getCpuFrequency(): String? = cpuMetricsCollector.getCpuFrequency()

    suspend fun getCpuCoreMetrics(): List<CpuCoreMetric> = cpuMetricsCollector.getCpuCoreMetrics()

    suspend fun readCpuUsageReading(useRoot: Boolean = false): CpuUsageReading =
        cpuMetricsCollector.readCpuUsageReading(useRoot)

    suspend fun requestRootAccess(timeoutMs: Long = ROOT_AUTHORIZATION_TIMEOUT_MS): RootAccess =
        cpuMetricsCollector.requestRootAccess(timeoutMs)

    suspend fun getCpuCoreMetricsWithRoot(): List<CpuCoreMetric> =
        cpuMetricsCollector.getCpuCoreMetricsWithRoot()

    fun getGpuFrequency(): String? = cpuMetricsCollector.getGpuFrequency()

    suspend fun getCpuUsagePercent(): Float? = cpuMetricsCollector.getCpuUsagePercent()

    fun getGpuUsagePercent(): Float? = cpuMetricsCollector.getGpuUsagePercent()

    private fun getUptime(): String = safeGet(statusUnknown) {
        val totalMinutes = SystemClock.elapsedRealtime() / 60_000
        val days = totalMinutes / (24 * 60)
        val hours = (totalMinutes % (24 * 60)) / 60
        val minutes = totalMinutes % 60
        "${days}d ${hours}h ${minutes}m"
    }

    private fun formatDensity(): String = safeGet(statusUnknown) {
        "%.2f".format(Locale.US, context.resources.displayMetrics.density)
    }

    private fun getDisplaySize(): String = safeGet(statusUnknown) {
        val configuration = context.resources.configuration
        "${configuration.screenWidthDp} x ${configuration.screenHeightDp} dp"
    }

    private fun getDeviceFeatures(): String = safeGet(statusUnknown) {
        val featureManager = context.packageManager
        buildList {
            if (featureManager.hasSystemFeature("android.hardware.camera")) add("Camera")
            if (featureManager.hasSystemFeature("android.hardware.nfc")) add("NFC")
            if (featureManager.hasSystemFeature("android.hardware.bluetooth")) add("Bluetooth")
            if (featureManager.hasSystemFeature("android.hardware.location.gps")) add("GPS")
            if (featureManager.hasSystemFeature("android.hardware.biometrics")) add("Biometrics")
        }.joinToString().ifBlank { statusUnknown }
    }

    private fun getBatteryLevel(batteryIntent: Intent?) = safeGet(context.getString(R.string.status_unknown)) {
        val intent = batteryIntent
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val percent = if (scale > 0 && level in 0..scale) {
            level * 100 / scale
        } else {
            // 部分设备的粘性广播缺少 level/scale，退回 BatteryManager 属性。
            (context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager)
                ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                ?.takeIf { it in 0..100 }
        }
        percent?.let { "$it%" } ?: context.getString(R.string.status_unknown)
    }

    private fun getBatteryCharging(batteryIntent: Intent?) = safeGet(context.getString(R.string.status_unknown)) {
        val status = batteryIntent?.getIntExtra(
            BatteryManager.EXTRA_STATUS,
            BatteryManager.BATTERY_STATUS_UNKNOWN,
        ) ?: BatteryManager.BATTERY_STATUS_UNKNOWN
        val charging = if (status == BatteryManager.BATTERY_STATUS_UNKNOWN) {
            (context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager)?.isCharging
        } else {
            status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
        }
        when (charging) {
            true -> context.getString(R.string.status_charging)
            false -> context.getString(R.string.status_not_charging)
            null -> context.getString(R.string.status_unknown)
        }
    }

    private fun getBatteryProperty(batteryIntent: Intent?, extraName: String): String = safeGet(statusUnknown) {
        val intent = batteryIntent ?: return@safeGet statusUnknown
        val value = intent.getIntExtra(extraName, -1)
        if (value < 0) return@safeGet statusUnknown
        if (extraName == BatteryManager.EXTRA_TEMPERATURE) {
            "%.1f C".format(Locale.US, value / 10f)
        } else {
            "$value mV"
        }
    }

    private fun getBatteryHealth(batteryIntent: Intent?): String = safeGet(statusUnknown) {
        val intent = batteryIntent ?: return@safeGet statusUnknown
        when (intent.getIntExtra(BatteryManager.EXTRA_HEALTH, -1)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> context.getString(R.string.status_health_good)
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> context.getString(R.string.status_health_overheat)
            BatteryManager.BATTERY_HEALTH_DEAD -> context.getString(R.string.status_health_dead)
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> context.getString(R.string.status_health_over_voltage)
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> context.getString(R.string.status_health_failure)
            BatteryManager.BATTERY_HEALTH_COLD -> context.getString(R.string.status_health_cold)
            else -> statusUnknown
        }
    }

    private fun getBatteryTechnology(batteryIntent: Intent?): String = safeGet(statusUnknown) {
        batteryIntent
            ?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)
            ?.takeIf { it.isNotBlank() }
            ?: statusUnknown
    }

    private fun getCameraCount(cameraIds: List<String>?) = safeGet(context.getString(R.string.status_unknown)) {
        cameraIds?.size?.toString() ?: context.getString(R.string.status_unknown)
    }

    private fun getNetworkType(nc: NetworkCapabilities?): String = safeGet(statusUnknown) {
        val caps = nc ?: return@safeGet statusUnknown
        when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> context.getString(R.string.status_wifi)
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> context.getString(R.string.status_cellular)
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> context.getString(R.string.status_ethernet)
            caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> context.getString(R.string.status_bluetooth)
            else -> context.getString(R.string.status_unknown)
        }
    }

    private fun getNetworkOperator() = safeGet(context.getString(R.string.status_unknown)) {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        tm.networkOperatorName ?: context.getString(R.string.status_unknown)
    }

    // minSdk 33 仍需支持，无新 API 替代
    @Suppress("DEPRECATION")
    private fun getSimState() = safeGet(context.getString(R.string.status_unknown)) {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        when (tm.simState) {
            TelephonyManager.SIM_STATE_READY -> context.getString(R.string.status_sim_ready)
            TelephonyManager.SIM_STATE_ABSENT -> context.getString(R.string.status_sim_absent)
            TelephonyManager.SIM_STATE_NETWORK_LOCKED -> context.getString(R.string.status_sim_network_locked)
            TelephonyManager.SIM_STATE_PIN_REQUIRED -> context.getString(R.string.status_sim_pin_required)
            TelephonyManager.SIM_STATE_PUK_REQUIRED -> context.getString(R.string.status_sim_puk_required)
            TelephonyManager.SIM_STATE_UNKNOWN -> context.getString(R.string.status_unknown)
            TelephonyManager.SIM_STATE_NOT_READY -> context.getString(R.string.status_sim_not_ready)
            TelephonyManager.SIM_STATE_PERM_DISABLED -> context.getString(R.string.status_sim_permanently_disabled)
            TelephonyManager.SIM_STATE_CARD_IO_ERROR -> context.getString(R.string.status_sim_io_error)
            TelephonyManager.SIM_STATE_CARD_RESTRICTED -> context.getString(R.string.status_sim_restricted)
            else -> context.getString(R.string.status_unknown_state)
        }
    }

    // ── DEVICE 补充项 ──

    private fun getSocManufacturer(): String = safeGet(statusUnknown) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MANUFACTURER else statusUnknown
    }

    private fun getSocModel(): String = safeGet(statusUnknown) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL else statusUnknown
    }

    // ── SYSTEM 补充项 ──

    private fun getJavaVmVersion(): String = safeGet(statusUnknown) {
        System.getProperty("java.vm.version") ?: statusUnknown
    }

    private fun getOpenGlVersion(): String = safeGet(statusUnknown) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        am.deviceConfigurationInfo.glEsVersion
    }

    private fun getGooglePlayServicesVersion(): String = safeGet(statusUnknown) {
        try {
            context.packageManager.getPackageInfo("com.google.android.gms", 0).versionName ?: statusUnknown
        } catch (_: android.content.pm.PackageManager.NameNotFoundException) {
            "not installed"
        }
    }

    private fun getTrebleSupport(): String = safeGet(statusUnknown) {
        val value = readSystemProperty("ro.treble.enabled") ?: return@safeGet statusUnknown
        if (value == "true") context.getString(R.string.status_supported) else context.getString(R.string.status_not_supported)
    }

    private fun getSensorCount(sensorList: List<Sensor>?): String = safeGet(statusUnknown) {
        sensorList?.size?.toString() ?: statusUnknown
    }

    private fun getBootTime(): String = safeGet(statusUnknown) {
        val bootMillis = System.currentTimeMillis() - SystemClock.elapsedRealtime()
        formatDateTime(bootMillis)
    }

    private fun getUsbDebuggingState(): String = safeGet(statusUnknown) {
        val enabled = Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
        if (enabled) context.getString(R.string.status_enabled) else context.getString(R.string.status_disabled)
    }

    private fun getLockScreenState(): String = safeGet(statusUnknown) {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            ?: return@safeGet statusUnknown
        if (km.isKeyguardSecure) context.getString(R.string.status_enabled) else context.getString(R.string.status_disabled)
    }

    private val dateTimeFormatter: java.time.format.DateTimeFormatter by lazy {
        java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", locale)
    }

    private fun formatDateTime(epochMillis: Long): String =
        dateTimeFormatter.format(
            java.time.Instant.ofEpochMilli(epochMillis)
                .atZone(java.time.ZoneId.systemDefault())
        )

    private val systemPropertiesGetMethod: java.lang.reflect.Method? by lazy {
        runCatching {
            Class.forName("android.os.SystemProperties")
                .getMethod("get", String::class.java)
        }.getOrNull()
    }

    private fun readSystemProperty(name: String): String? = runCatching {
        (systemPropertiesGetMethod?.invoke(null, name) as? String)?.takeIf { it.isNotBlank() }
    }.getOrNull()

    // ── LOCALE 补充项 ──

    private fun getTimezoneOffset(): String = safeGet(statusUnknown) {
        val offsetMillis = TimeZone.getDefault().getOffset(System.currentTimeMillis())
        val totalMinutes = offsetMillis / 60_000
        val sign = if (totalMinutes >= 0) "+" else "-"
        val abs = kotlin.math.abs(totalMinutes)
        "UTC%s%02d:%02d".format(Locale.US, sign, abs / 60, abs % 60)
    }

    private fun getLocaleCurrency(): String = safeGet(statusUnknown) {
        val currency = Currency.getInstance(locale)
        "${currency.currencyCode} (${currency.symbol})"
    }

    private fun getSystemLocales(): String = safeGet(statusUnknown) {
        val locales = context.resources.configuration.locales
        (0 until locales.size()).joinToString { locales.get(it).toLanguageTag() }
    }

    private fun get24HourFormat(): String = safeGet(statusUnknown) {
        if (android.text.format.DateFormat.is24HourFormat(context)) {
            context.getString(R.string.status_enabled)
        } else {
            context.getString(R.string.status_disabled)
        }
    }

    // ── DISPLAY 补充项 ──

    private fun getOrientation(): String = safeGet(statusUnknown) {
        when (context.resources.configuration.orientation) {
            Configuration.ORIENTATION_LANDSCAPE -> context.getString(R.string.status_landscape)
            Configuration.ORIENTATION_PORTRAIT -> context.getString(R.string.status_portrait)
            else -> statusUnknown
        }
    }

    private fun getDarkModeState(): String = safeGet(statusUnknown) {
        val nightMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        if (nightMode == Configuration.UI_MODE_NIGHT_YES) {
            context.getString(R.string.status_enabled)
        } else {
            context.getString(R.string.status_disabled)
        }
    }

    private fun getHdrSupport(): String = safeGet(statusUnknown) {
        val display = defaultDisplay() ?: return@safeGet statusUnknown
        if (display.isHdr) context.getString(R.string.status_supported) else context.getString(R.string.status_not_supported)
    }

    private fun getWideColorGamutSupport(): String = safeGet(statusUnknown) {
        val display = defaultDisplay() ?: return@safeGet statusUnknown
        if (display.isWideColorGamut) context.getString(R.string.status_supported) else context.getString(R.string.status_not_supported)
    }

    private fun getScreenBrightness(): String = safeGet(statusUnknown) {
        readScreenBrightnessPercent(context)?.let { "$it%" } ?: statusUnknown
    }

    private fun getScreenTimeout(): String = safeGet(statusUnknown) {
        val millis = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT)
        val seconds = millis / 1000
        if (seconds >= 60) "${seconds / 60} min" else "$seconds s"
    }

    private fun getSupportedRefreshRates(): String = safeGet(statusUnknown) {
        val rates = defaultDisplay()?.supportedModes
            ?.map { it.refreshRate }
            ?.distinct()
            ?.sorted()
            .orEmpty()
        if (rates.isEmpty()) statusUnknown
        else rates.joinToString { "%.0f Hz".format(Locale.US, it) }
    }

    private fun getRefreshRate(): String = safeGet(statusUnknown) {
        defaultDisplay()?.mode?.refreshRate
            ?.let { "%.0f Hz".format(Locale.US, it) }
            ?: statusUnknown
    }

    /**
     * 取默认 Display。
     *
     * 不能使用 Context.getDisplay()：本类的 Context 由
     * applicationContext.createConfigurationContext() 派生，不与任何显示关联，
     * 调用会抛 UnsupportedOperationException，使刷新率/HDR/广色域/支持刷新率
     * 四个字段永远读不到并静默消失。
     */
    private fun defaultDisplay(): Display? =
        (context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager)
            ?.getDisplay(Display.DEFAULT_DISPLAY)

    // ── STORAGE 补充项 ──

    private fun getLowMemoryState(mi: ActivityManager.MemoryInfo): String = safeGet(statusUnknown) {
        if (mi.lowMemory) context.getString(R.string.status_yes) else context.getString(R.string.status_no)
    }

    private fun getMemoryThreshold(mi: ActivityManager.MemoryInfo): String = safeGet(statusUnknown) {
        "${mi.threshold / 1024 / 1024} MB"
    }

    private fun getAppHeapLimit(): String = safeGet(statusUnknown) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        "${am.memoryClass} MB / ${am.largeMemoryClass} MB"
    }

    private fun getStorageEmulated(): String = safeGet(statusUnknown) {
        if (Environment.isExternalStorageEmulated()) context.getString(R.string.status_yes) else context.getString(R.string.status_no)
    }

    private fun getStorageRemovable(): String = safeGet(statusUnknown) {
        if (Environment.isExternalStorageRemovable()) context.getString(R.string.status_yes) else context.getString(R.string.status_no)
    }

    // ── BATTERY 补充项 ──

    private fun getBatteryPlugType(batteryIntent: Intent?): String = safeGet(statusUnknown) {
        val intent = batteryIntent ?: return@safeGet statusUnknown
        when (intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)) {
            BatteryManager.BATTERY_PLUGGED_AC -> context.getString(R.string.status_plugged_ac)
            BatteryManager.BATTERY_PLUGGED_USB -> context.getString(R.string.status_plugged_usb)
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> context.getString(R.string.status_plugged_wireless)
            0 -> context.getString(R.string.status_unplugged)
            else -> statusUnknown
        }
    }

    private fun getBatteryCurrentNow(): String = safeGet(statusUnknown) {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val microAmps = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        if (microAmps == Int.MIN_VALUE || microAmps == 0) return@safeGet statusUnknown
        "%.0f mA".format(Locale.US, kotlin.math.abs(microAmps) / 1000f)
    }

    private fun getBatteryChargeCounter(): String = safeGet(statusUnknown) {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val microAmpHours = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        if (microAmpHours <= 0) return@safeGet statusUnknown
        "${microAmpHours / 1000} mAh"
    }

    private fun getBatteryDesignCapacity(): String = safeGet(statusUnknown) {
        readFirstLine("/sys/class/power_supply/battery/charge_full_design")
            ?.trim()?.toLongOrNull()
            ?.takeIf { it > 0 }
            ?.let { "${it / 1000} mAh" }
            ?: statusUnknown
    }

    private fun getBatteryCycleCount(batteryIntent: Intent?): String = safeGet(statusUnknown) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val count = batteryIntent?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1) ?: -1
            if (count > 0) return@safeGet count.toString()
        }
        readFirstLine("/sys/class/power_supply/battery/cycle_count")
            ?.trim()?.toIntOrNull()
            ?.takeIf { it > 0 }
            ?.toString()
            ?: statusUnknown
    }

    private fun readFirstLine(vararg paths: String): String? = paths.firstNotNullOfOrNull { path ->
        runCatching { File(path).bufferedReader().use { it.readLine() } }
            .getOrNull()
            ?.trim()
            ?.takeIf { it.isNotBlank() }
    }

    private fun getPowerSaveMode(): String = safeGet(statusUnknown) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
            ?: return@safeGet statusUnknown
        if (pm.isPowerSaveMode) context.getString(R.string.status_enabled) else context.getString(R.string.status_disabled)
    }

    // ── NETWORK 补充项 ──

    private fun getSimOperator(): String = safeGet(statusUnknown) {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        tm.simOperatorName?.takeIf { it.isNotBlank() } ?: statusUnknown
    }

    private fun getSimCountry(): String = safeGet(statusUnknown) {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        tm.simCountryIso?.takeIf { it.isNotBlank() }?.uppercase(Locale.US) ?: statusUnknown
    }

    // PHONE_TYPE_CDMA 为稳定常量，框架标记弃用但无替代值
    @Suppress("DEPRECATION")
    private fun getPhoneType(): String = safeGet(statusUnknown) {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        when (tm.phoneType) {
            TelephonyManager.PHONE_TYPE_GSM -> "GSM"
            TelephonyManager.PHONE_TYPE_CDMA -> "CDMA"
            TelephonyManager.PHONE_TYPE_SIP -> "SIP"
            TelephonyManager.PHONE_TYPE_NONE -> context.getString(R.string.status_none)
            else -> statusUnknown
        }
    }

    private fun getWifiEnabledState(): String = safeGet(statusUnknown) {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            ?: return@safeGet statusUnknown
        if (wm.isWifiEnabled) context.getString(R.string.status_enabled) else context.getString(R.string.status_disabled)
    }

    private fun getNetworkMetered(cm: ConnectivityManager?): String = safeGet(statusUnknown) {
        val connectivityManager = cm ?: return@safeGet statusUnknown
        if (connectivityManager.isActiveNetworkMetered) context.getString(R.string.status_yes) else context.getString(R.string.status_no)
    }

    private fun getVpnState(nc: NetworkCapabilities?): String = safeGet(statusUnknown) {
        val caps = nc ?: return@safeGet statusUnknown
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
            context.getString(R.string.status_enabled)
        } else {
            context.getString(R.string.status_disabled)
        }
    }

    private fun getAirplaneModeState(): String = safeGet(statusUnknown) {
        val enabled = Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
        if (enabled) context.getString(R.string.status_enabled) else context.getString(R.string.status_disabled)
    }

    private fun getDataRoamingState(): String = safeGet(statusUnknown) {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        if (tm.isNetworkRoaming) context.getString(R.string.status_yes) else context.getString(R.string.status_no)
    }

    private fun getNetworkLinkSpeed(nc: NetworkCapabilities?): String = safeGet(statusUnknown) {
        val caps = nc ?: return@safeGet statusUnknown
        val down = caps.linkDownstreamBandwidthKbps / 1000
        val up = caps.linkUpstreamBandwidthKbps / 1000
        if (down <= 0 && up <= 0) return@safeGet statusUnknown
        val downStr = if (down > 0) "$down" else "?"
        val upStr = if (up > 0) "$up" else "?"
        "↓ $downStr Mbps / ↑ $upStr Mbps"
    }

    // ── APP 补充项 ──

    private fun getAppFirstInstallTime(p: PackageInfo?): String = safeGet(statusUnknown) {
        val pkg = p ?: return@safeGet statusUnknown
        formatDateTime(pkg.firstInstallTime)
    }

    private fun getAppLastUpdateTime(p: PackageInfo?): String = safeGet(statusUnknown) {
        val pkg = p ?: return@safeGet statusUnknown
        formatDateTime(pkg.lastUpdateTime)
    }

    private fun getAppTargetSdk(): String = safeGet(statusUnknown) {
        context.applicationInfo.targetSdkVersion.toString()
    }

    private fun getAppMinSdk(): String = safeGet(statusUnknown) {
        context.applicationInfo.minSdkVersion.toString()
    }

    private fun getAppInstaller(): String = safeGet(statusUnknown) {
        context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
            ?: context.getString(R.string.status_sideloaded)
    }

    /**
     * 当前应用可见的已安装包数量。
     *
     * Android 11+ 的 package visibility 会让结果小于设备实际安装数，因此展示为
     * 「可见应用数」；本应用不申请 QUERY_ALL_PACKAGES，也不要求额外特殊权限。
     */
    private fun formatInstalledAppCount(count: Int?): String =
        count?.toString() ?: statusUnknown

    private fun infoItem(keyResId: Int, value: String, category: InfoCategory): DeviceInfoItem? {
        val normalizedValue = value.trim()
        if (normalizedValue.isBlank() || normalizedValue == statusUnknown) return null
        return DeviceInfoItem(
            key = context.resources.getResourceEntryName(keyResId),
            keyResId = keyResId,
            value = normalizedValue,
            category = category
        )
    }

}
