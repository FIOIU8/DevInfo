/*
 * Copyright (C) 2026 FIOIU8
 *
 * SPDX-License-Identifier: MIT
 */

package com.fioiu8.devinfo.feature.main

import android.content.ClipData
import android.hardware.camera2.CameraCharacteristics
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fioiu8.devinfo.core.model.CameraHardwareInfo
import com.fioiu8.devinfo.core.model.DeviceInfoItem
import com.fioiu8.devinfo.core.model.HardwareDetailPage
import com.fioiu8.devinfo.core.model.HardwareDetailsSnapshot
import com.fioiu8.devinfo.core.model.ItemWithVisibility
import com.fioiu8.devinfo.core.model.MotionSensorSample
import com.fioiu8.devinfo.core.model.MotionSensorSnapshot
import com.fioiu8.devinfo.core.model.MotionSensorType
import com.fioiu8.devinfo.core.model.OverviewSnapshot
import com.fioiu8.devinfo.core.model.SensorHardwareInfo
import com.fioiu8.devinfo.core.model.hardwareDetailPage
import com.fioiu8.devinfo.core.privacy.MASKED_VALUE
import com.fioiu8.devinfo.core.privacy.SensitiveKeys
import com.fioiu8.devinfo.ui.DevInfoPullToRefresh
import com.fioiu8.devinfo.ui.DevInfoCard
import com.fioiu8.devinfo.ui.DevInfoCardLevel
import com.fioiu8.devinfo.ui.DevInfoSegmentHeader
import com.fioiu8.devinfo.ui.rememberDevInfoMessageHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.absoluteValue

private val hardwarePages = HardwareDetailPage.entries
private const val SENSOR_SECTION_KEY_PREFIX = "sensors_section:"

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HardwareDetailsPage(
    itemsState: List<ItemWithVisibility>,
    isLoading: Boolean,
    overviewSnapshot: StateFlow<OverviewSnapshot>,
    hardwareDetailsState: StateFlow<HardwareDetailsUiState>,
    motionSensors: StateFlow<MotionSensorSnapshot>,
    initialPage: HardwareDetailPage,
    maskSensitive: Boolean = true,
    onRefresh: suspend () -> Unit,
    onRetryHardwareDetails: () -> Unit,
    onSensorPageVisibilityChanged: (Boolean) -> Unit
) {
    val overview by overviewSnapshot.collectAsStateWithLifecycle()
    val detailsState by hardwareDetailsState.collectAsStateWithLifecycle()
    val hardware = detailsState.snapshot
    val itemsByPage = remember(itemsState) {
        itemsState
            .groupBy { it.item.hardwareDetailPage() }
            .mapValues { (_, items) -> items.map(ItemWithVisibility::item) }
    }
    // 只在首次组合时估算目标分段位置；后续数据更新不应把用户拉回顶部。
    val initialIndex = remember(initialPage) {
        estimateSectionIndex(initialPage, overview, hardware, itemsByPage)
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val clipboard = LocalClipboard.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val showMessage = rememberDevInfoMessageHandler()
    var isRefreshing by remember { mutableStateOf(false) }
    // 揭示状态不持久化：刷新、切换分类或旋转后重新遮罩。
    var revealedKeys by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(itemsState, initialPage) { revealedKeys = emptySet() }

    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            onRefresh()
            isRefreshing = false
        }
    }

    // 传感器采样只在传感器分段真正进入视口时开启，滚动离开后立即停止。
    val sensorsVisible by remember(listState) {
        derivedStateOf {
            listState.layoutInfo.visibleItemsInfo.any { info ->
                info.key.toString().startsWith(SENSOR_SECTION_KEY_PREFIX)
            }
        }
    }
    LaunchedEffect(sensorsVisible) {
        onSensorPageVisibilityChanged(sensorsVisible)
    }
    DisposableEffect(Unit) {
        onDispose { onSensorPageVisibilityChanged(false) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        HardwareDetailsStatus(detailsState, onRetryHardwareDetails)
        DevInfoPullToRefresh(
            isRefreshing = isRefreshing,
            onRefresh = { isRefreshing = true },
            modifier = Modifier.weight(1f),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
            ) {
                if (isLoading && itemsState.isEmpty()) {
                    item(key = "loading") {
                        EmptyState(stringResource(R.string.overview_loading))
                    }
                }
                hardwarePages.forEach { page ->
                    stickyHeader(key = "section:${page.name}") {
                        DevInfoSegmentHeader(stringResource(page.titleRes()))
                    }
                    hardwarePageItems(
                        page = page,
                        items = itemsByPage[page].orEmpty(),
                        overview = overview,
                        hardware = hardware,
                        motionSensors = motionSensors,
                        resources = resources,
                        clipboard = clipboard,
                        coroutineScope = scope,
                        showMessage = showMessage,
                        maskSensitive = maskSensitive,
                        revealedKeys = revealedKeys,
                        onToggleReveal = { key ->
                            revealedKeys = if (key in revealedKeys) {
                                revealedKeys - key
                            } else {
                                revealedKeys + key
                            }
                        },
                    )
                }
                item(key = "bottom_spacer") {
                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }
}

/** Keeps feedback visible when the route opens directly at a lower hardware section. */
@Composable
private fun HardwareDetailsStatus(state: HardwareDetailsUiState, onRetry: () -> Unit) {
    if (state.isLoading) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
                text = stringResource(
                    if (state.hasLoaded) R.string.hardware_details_refreshing else R.string.hardware_details_loading,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (state.hasError) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(
                    if (state.hasLoaded) R.string.hardware_details_refresh_failed else R.string.hardware_details_load_failed,
                ),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
        }
    }
}

private fun LazyListScope.hardwarePageItems(
    page: HardwareDetailPage,
    items: List<DeviceInfoItem>,
    overview: OverviewSnapshot,
    hardware: HardwareDetailsSnapshot,
    motionSensors: StateFlow<MotionSensorSnapshot>,
    resources: android.content.res.Resources,
    clipboard: androidx.compose.ui.platform.Clipboard,
    coroutineScope: kotlinx.coroutines.CoroutineScope,
    showMessage: (String) -> Unit,
    maskSensitive: Boolean,
    revealedKeys: Set<String>,
    onToggleReveal: (String) -> Unit,
) {
    val itemList = items
    when (page) {
            HardwareDetailPage.DEVICE -> {
                item {
                    val model = itemList.firstValue("device_model")
                    val maker = itemList.firstValue("device_manufacturer")
                    DetailHero(
                        icon = Icons.Outlined.Memory,
                        title = model ?: stringResource(R.string.title_page_device),
                        value = maker ?: stringResource(R.string.status_unavailable),
                        supporting = stringResource(R.string.hardware_device_summary)
                    )
                }
                addInfoRows(
                    this,
                    itemList,
                    resources,
                    clipboard,
                    coroutineScope,
                    showMessage,
                    maskSensitive,
                    revealedKeys,
                    onToggleReveal,
                )
            }

            HardwareDetailPage.DISPLAY -> {
                item {
                    DetailHero(
                        icon = Icons.Outlined.Memory,
                        title = stringResource(R.string.title_page_display),
                        value = itemList.firstValue("display_size") ?: stringResource(R.string.status_unavailable),
                        supporting = itemList.firstValue("display_refresh_rate")
                            ?: stringResource(R.string.hardware_display_summary)
                    )
                }
                addInfoRows(
                    this,
                    itemList,
                    resources,
                    clipboard,
                    coroutineScope,
                    showMessage,
                    maskSensitive,
                    revealedKeys,
                    onToggleReveal,
                )
            }

            HardwareDetailPage.SOC_STORAGE -> {
                item {
                    DetailHero(
                        icon = Icons.Outlined.Memory,
                        title = itemList.firstValue("device_soc_model") ?: stringResource(R.string.title_page_soc),
                        value = overview.cpuFrequency ?: stringResource(R.string.status_unavailable),
                        supporting = stringResource(R.string.hardware_cpu_frequency)
                    )
                }
                item {
                    RuntimeMetricSection(
                        title = stringResource(R.string.hardware_cpu_usage),
                        percent = overview.cpuUsage
                    )
                }
                overview.gpuUsage?.let { percent ->
                    item {
                        RuntimeMetricSection(
                            title = stringResource(R.string.hardware_gpu_usage),
                            percent = percent
                        )
                    }
                }
                addInfoRows(
                    this,
                    itemList,
                    resources,
                    clipboard,
                    coroutineScope,
                    showMessage,
                    maskSensitive,
                    revealedKeys,
                    onToggleReveal,
                )
            }

            HardwareDetailPage.BATTERY_NETWORK -> {
                item {
                    val battery = itemList.firstValue("battery_level_label")
                        ?: stringResource(R.string.status_unavailable)
                    DetailHero(
                        icon = Icons.Outlined.Memory,
                        title = stringResource(R.string.title_page_battery_network),
                        value = battery,
                        supporting = itemList.firstValue("network_type")
                            ?: stringResource(R.string.hardware_network_summary)
                    )
                }
                overview.batteryLevel?.let { level ->
                    item { RuntimeMetricSection(stringResource(R.string.title_page_battery), level.toFloat()) }
                }
                addInfoRows(
                    this,
                    itemList,
                    resources,
                    clipboard,
                    coroutineScope,
                    showMessage,
                    maskSensitive,
                    revealedKeys,
                    onToggleReveal,
                )
            }

            HardwareDetailPage.CAMERA -> {
                item {
                    DetailHero(
                        icon = Icons.Outlined.CameraAlt,
                        title = stringResource(R.string.title_page_camera),
                        value = stringResource(
                            R.string.hardware_camera_count,
                            itemList.firstValue("network_camera_count")
                                ?: if (hardware.cameraAccessAvailable) {
                                    hardware.cameras.size.toString()
                                } else {
                                    stringResource(R.string.status_unavailable)
                                }
                        ),
                        supporting = if (hardware.cameraAccessAvailable) {
                            stringResource(R.string.hardware_camera_summary)
                        } else {
                            stringResource(R.string.hardware_camera_access_unavailable)
                        }
                    )
                }
                items(hardware.cameras, key = CameraHardwareInfo::id) { camera ->
                    CameraInfoCard(camera)
                }
                if (hardware.cameras.isEmpty() && hardware.cameraAccessAvailable) {
                    item { EmptyState(stringResource(R.string.hardware_no_cameras)) }
                }
                addInfoRows(
                    this,
                    itemList,
                    resources,
                    clipboard,
                    coroutineScope,
                    showMessage,
                    maskSensitive,
                    revealedKeys,
                    onToggleReveal,
                )
            }

            HardwareDetailPage.SENSORS -> {
                item {
                    DetailHero(
                        icon = Icons.Outlined.Sensors,
                        title = stringResource(R.string.title_page_sensors),
                        value = if (hardware.sensorAccessAvailable) {
                            stringResource(R.string.hardware_sensor_count, hardware.sensors.size)
                        } else {
                            stringResource(R.string.status_unavailable)
                        },
                        supporting = if (hardware.sensorAccessAvailable) {
                            stringResource(R.string.hardware_sensor_summary)
                        } else {
                            stringResource(R.string.hardware_sensor_access_unavailable)
                        }
                    )
                }
                item(key = "sensors_section:live") {
                    MotionSensorSection(motionSensors)
                }
                if (hardware.sensors.isEmpty()) {
                    item(key = "sensors_section:empty") {
                        EmptyState(
                            stringResource(
                                if (hardware.sensorAccessAvailable) {
                                    R.string.hardware_no_sensors
                                } else {
                                    R.string.hardware_sensor_access_unavailable
                                }
                            )
                        )
                    }
                } else {
                    itemsIndexed(
                        hardware.sensors,
                        key = { index, sensor -> "sensors_section:item:$index:${sensor.type}" }
                    ) { _, sensor ->
                        SensorInfoCard(sensor)
                    }
                }
                addInfoRows(
                    this,
                    itemList,
                    resources,
                    clipboard,
                    coroutineScope,
                    showMessage,
                    maskSensitive,
                    revealedKeys,
                    onToggleReveal,
                )
            }

            HardwareDetailPage.MORE -> {
                item {
                    DetailHero(
                        icon = Icons.Outlined.Memory,
                        title = stringResource(R.string.title_page_more),
                        value = stringResource(R.string.items_count, itemList.size),
                        supporting = stringResource(R.string.hardware_more_summary)
                    )
                }
                addInfoRows(
                    this,
                    itemList,
                    resources,
                    clipboard,
                    coroutineScope,
                    showMessage,
                    maskSensitive,
                    revealedKeys,
                    onToggleReveal,
                )
            }
        }
    }

private fun addInfoRows(
    scope: androidx.compose.foundation.lazy.LazyListScope,
    items: List<DeviceInfoItem>,
    resources: android.content.res.Resources,
    clipboard: androidx.compose.ui.platform.Clipboard,
    coroutineScope: kotlinx.coroutines.CoroutineScope,
    showMessage: (String) -> Unit,
    maskSensitive: Boolean,
    revealedKeys: Set<String>,
    onToggleReveal: (String) -> Unit,
) {
    if (items.isEmpty()) return
    scope.item {
        Text(
            text = resources.getString(R.string.hardware_details_section),
            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
            style = MaterialTheme.typography.titleMediumEmphasized
        )
    }
    scope.items(items, key = DeviceInfoItem::key) { item ->
        InfoValueRow(
            label = resources.getString(item.keyResId),
            value = item.value,
            key = item.key,
            maskSensitive = maskSensitive,
            revealed = item.key in revealedKeys,
            onToggleReveal = { onToggleReveal(item.key) },
            onCopy = {
                coroutineScope.launch {
                    clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(null, item.value)))
                }
                showMessage(resources.getString(R.string.copied_to_clipboard, resources.getString(item.keyResId)))
            }
        )
    }
}

@Composable
private fun DetailHero(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    value: String,
    supporting: String
) {
    DevInfoCard(
        level = DevInfoCardLevel.EMPHASIS,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmallEmphasized,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = supporting,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun InfoValueRow(
    label: String,
    value: String,
    key: String,
    maskSensitive: Boolean,
    revealed: Boolean,
    onToggleReveal: () -> Unit,
    onCopy: () -> Unit,
) {
    val sensitive = SensitiveKeys.isSensitive(key)
    val masked = sensitive && maskSensitive && !revealed
    val hiddenLabel = stringResource(R.string.privacy_value_hidden)
    DevInfoCard(
        level = DevInfoCardLevel.DETAIL_ROW,
        modifier = Modifier.fillMaxWidth(),
        onClick = { if (masked) onToggleReveal() else onCopy() },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 11.dp, end = 6.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = if (masked) MASKED_VALUE else value,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = if (masked) {
                        Modifier.clearAndSetSemantics { contentDescription = hiddenLabel }
                    } else {
                        Modifier
                    },
                )
            }
            if (sensitive && maskSensitive) {
                IconButton(onClick = onToggleReveal) {
                    Icon(
                        imageVector = if (revealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = stringResource(
                            if (revealed) R.string.privacy_hide_value else R.string.privacy_show_value
                        ),
                    )
                }
            }
            IconButton(onClick = onCopy, enabled = !masked) {
                Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.hardware_copy_value))
            }
        }
    }
}

@Composable
private fun RuntimeMetricSection(title: String, percent: Float?) {
    DevInfoCard(
        level = DevInfoCardLevel.CARD,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(title, style = MaterialTheme.typography.titleSmallEmphasized)
                Text(
                    text = percent?.let { "${it.toInt().coerceIn(0, 100)}%" }
                        ?: stringResource(R.string.status_unavailable),
                    style = MaterialTheme.typography.titleSmallEmphasized
                )
            }
            percent?.let {
                LinearProgressIndicator(
                    progress = { it.coerceIn(0f, 100f) / 100f },
                    modifier = Modifier.fillMaxWidth(),
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            }
        }
    }
}

@Composable
private fun CameraInfoCard(camera: CameraHardwareInfo) {
    val characteristics = camera.characteristicsAvailable
    val unavailable = stringResource(R.string.status_unavailable)
    val facing = when (camera.lensFacing) {
        CameraCharacteristics.LENS_FACING_FRONT -> stringResource(R.string.hardware_camera_front)
        CameraCharacteristics.LENS_FACING_BACK -> stringResource(R.string.hardware_camera_back)
        CameraCharacteristics.LENS_FACING_EXTERNAL -> stringResource(R.string.hardware_camera_external)
        else -> unavailable
    }
    val focalLength = camera.focalLengthsMm.takeIf { it.isNotEmpty() }
        ?.joinToString { formatSensorValue(it) + " mm" } ?: unavailable
    val physicalSize = camera.physicalWidthMm?.let { width ->
        camera.physicalHeightMm?.let { height ->
            "${formatSensorValue(width)} × ${formatSensorValue(height)} mm"
        }
    } ?: unavailable
    val pixelSize = if (camera.pixelWidth != null && camera.pixelHeight != null) {
        "${camera.pixelWidth} × ${camera.pixelHeight}"
    } else {
        unavailable
    }
    HardwareDataCard(
        icon = Icons.Outlined.CameraAlt,
        title = stringResource(R.string.hardware_camera_id, camera.id),
        rows = listOf(
            stringResource(R.string.hardware_camera_facing) to facing,
            stringResource(R.string.hardware_camera_focal_length) to focalLength,
            stringResource(R.string.hardware_camera_sensor_size) to physicalSize,
            stringResource(R.string.hardware_camera_pixel_array) to pixelSize,
            stringResource(R.string.hardware_camera_orientation) to
                (camera.sensorOrientationDegrees?.let { "$it°" } ?: unavailable)
        ),
        supporting = if (characteristics) null else stringResource(R.string.hardware_camera_characteristics_unavailable)
    )
}

@Composable
private fun SensorInfoCard(sensor: SensorHardwareInfo) {
    val unavailable = stringResource(R.string.status_unavailable)
    HardwareDataCard(
        icon = Icons.Outlined.Sensors,
        title = sensor.name.ifBlank { sensor.typeName },
        rows = listOf(
            stringResource(R.string.hardware_sensor_type) to sensor.typeName,
            stringResource(R.string.hardware_sensor_vendor) to sensor.vendor.ifBlank { unavailable },
            stringResource(R.string.hardware_sensor_range) to (sensor.maxRange?.let(::formatSensorValue) ?: unavailable),
            stringResource(R.string.hardware_sensor_resolution) to (sensor.resolution?.let(::formatSensorValue) ?: unavailable),
            stringResource(R.string.hardware_sensor_power) to
                (sensor.powerMilliAmps?.let { "${formatSensorValue(it)} mA" } ?: unavailable),
            stringResource(R.string.hardware_sensor_rate) to
                (sensor.minDelayMicros?.let { if (it == 0) unavailable else "${1_000_000L / it} Hz" } ?: unavailable)
        )
    )
}

@Composable
private fun HardwareDataCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    rows: List<Pair<String, String>>,
    supporting: String? = null
) {
    DevInfoCard(
        level = DevInfoCardLevel.CARD,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(title, style = MaterialTheme.typography.titleSmallEmphasized)
            }
            supporting?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            rows.forEach { (label, value) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun LiveMotionCard(snapshot: MotionSensorSnapshot) {
    val accelerometer = snapshot.accelerometer
    val gyroscope = snapshot.gyroscope
    DevInfoCard(
        level = DevInfoCardLevel.CARD,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(R.string.hardware_sensor_live),
                style = MaterialTheme.typography.titleMediumEmphasized
            )
            MotionReadingRow(stringResource(R.string.hardware_sensor_accelerometer), accelerometer, "m/s²")
            MotionReadingRow(stringResource(R.string.hardware_sensor_gyroscope), gyroscope, "rad/s")
            SensorHistoryGraph(snapshot.samples)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                SensorLegend(stringResource(R.string.hardware_axis_x), MaterialTheme.colorScheme.primary)
                SensorLegend(stringResource(R.string.hardware_axis_y), MaterialTheme.colorScheme.secondary)
                SensorLegend(stringResource(R.string.hardware_axis_z), MaterialTheme.colorScheme.tertiary)
            }
        }
    }
}

@Composable
private fun MotionReadingRow(label: String, sample: MotionSensorSample?, unit: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, style = MaterialTheme.typography.labelLargeEmphasized)
        Text(
            text = sample?.let {
                "X ${formatSensorValue(it.x)}  ·  Y ${formatSensorValue(it.y)}  ·  Z ${formatSensorValue(it.z)} $unit"
            } ?: stringResource(R.string.status_unavailable),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SensorHistoryGraph(samples: List<MotionSensorSample>) {
    val gyroSamples = remember(samples) { samples.filter { it.type == MotionSensorType.GYROSCOPE } }
    val colors = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.tertiary
    )
    Canvas(Modifier.fillMaxWidth().height(136.dp)) {
        val top = 4.dp.toPx()
        val graphHeight = size.height - top * 2
        val middle = top + graphHeight / 2f
        drawLine(
            color = colors[0].copy(alpha = 0.25f),
            start = androidx.compose.ui.geometry.Offset(0f, middle),
            end = androidx.compose.ui.geometry.Offset(size.width, middle),
            strokeWidth = 1.dp.toPx()
        )
        if (gyroSamples.size < 2) return@Canvas
        val allValues = gyroSamples.flatMap { listOf(it.x, it.y, it.z) }
        val magnitude = maxOf(allValues.maxOrNull()?.absoluteValue ?: 1f, 0.05f)
        val axisValues = listOf(
            gyroSamples.map(MotionSensorSample::x),
            gyroSamples.map(MotionSensorSample::y),
            gyroSamples.map(MotionSensorSample::z)
        )
        axisValues.forEachIndexed { axis, values ->
            val path = Path()
            values.forEachIndexed { index, value ->
                val x = size.width * index / (values.lastIndex).coerceAtLeast(1)
                val y = middle - (value / magnitude).coerceIn(-1f, 1f) * graphHeight / 2f
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, colors[axis], style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}

@Composable
private fun SensorLegend(label: String, color: androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(8.dp), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) { drawCircle(color) }
        }
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun EmptyState(message: String) {
    Text(
        text = message,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 20.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

private fun List<DeviceInfoItem>.firstValue(key: String): String? = firstOrNull { it.key == key }?.value

private fun infoRowsCount(items: List<DeviceInfoItem>): Int =
    if (items.isEmpty()) 0 else 1 + items.size

/**
 * 估算某个分段标题在单列表中的索引，供从概览分类直接跳转使用。
 *
 * 计数必须与 [hardwarePageItems] 的实际发射顺序一致；可选的运行指标只在数据
 * 已存在时发射，因此这里同样按当前快照判断。
 */
private fun estimateSectionIndex(
    page: HardwareDetailPage,
    overview: OverviewSnapshot,
    hardware: HardwareDetailsSnapshot,
    itemsByPage: Map<HardwareDetailPage, List<DeviceInfoItem>>,
): Int {
    var index = 0
    for (candidate in hardwarePages) {
        if (candidate == page) return index
        index += 1 // sticky header
        index += when (candidate) {
            HardwareDetailPage.DEVICE -> 1
            HardwareDetailPage.DISPLAY -> 1
            HardwareDetailPage.SOC_STORAGE -> 2 + if (overview.gpuUsage != null) 1 else 0
            HardwareDetailPage.BATTERY_NETWORK -> 1 + if (overview.batteryLevel != null) 1 else 0
            HardwareDetailPage.CAMERA -> 1 + hardware.cameras.size +
                if (hardware.cameras.isEmpty() && hardware.cameraAccessAvailable) 1 else 0
            HardwareDetailPage.SENSORS -> 2 + if (hardware.sensors.isEmpty()) 1 else hardware.sensors.size
            HardwareDetailPage.MORE -> 1
        }
        index += infoRowsCount(itemsByPage[candidate].orEmpty())
    }
    return index
}

@Composable
private fun MotionSensorSection(motionSensors: StateFlow<MotionSensorSnapshot>) {
    val motion by motionSensors.collectAsStateWithLifecycle()
    LiveMotionCard(motion)
}

private fun HardwareDetailPage.titleRes(): Int = when (this) {
    HardwareDetailPage.DEVICE -> R.string.title_page_device
    HardwareDetailPage.DISPLAY -> R.string.title_page_display
    HardwareDetailPage.SOC_STORAGE -> R.string.title_page_soc
    HardwareDetailPage.BATTERY_NETWORK -> R.string.title_page_battery_network
    HardwareDetailPage.CAMERA -> R.string.title_page_camera
    HardwareDetailPage.SENSORS -> R.string.title_page_sensors
    HardwareDetailPage.MORE -> R.string.title_page_more
}

private fun formatSensorValue(value: Float): String = String.format(Locale.getDefault(), "%.2f", value)
