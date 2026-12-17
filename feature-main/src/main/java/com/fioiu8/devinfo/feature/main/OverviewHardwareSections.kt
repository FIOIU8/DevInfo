/*
 * Copyright (C) 2026 FIOIU8
 *
 * SPDX-License-Identifier: MIT
 */

package com.fioiu8.devinfo.feature.main

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fioiu8.devinfo.core.model.LiveHardwareSnapshot
import com.fioiu8.devinfo.core.model.OverviewSnapshot
import com.fioiu8.devinfo.ui.DevInfoAlertDialog
import com.fioiu8.devinfo.ui.DevInfoCard
import com.fioiu8.devinfo.ui.DevInfoCardLevel
import com.fioiu8.devinfo.ui.DevInfoDialogAction

@Composable
internal fun HardwareSensorsCard(
    snapshot: LiveHardwareSnapshot,
    stackValues: Boolean
) {
    DevInfoCard(
        level = DevInfoCardLevel.CARD,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Refresh, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.overview_hardware_title), style = MaterialTheme.typography.titleMediumEmphasized)
            }
            val sensorValues = listOf(
                Triple(Icons.Outlined.Refresh, stringResource(R.string.overview_motion), when {
                    !snapshot.motionAvailable -> stringResource(R.string.status_unavailable)
                    snapshot.moving -> stringResource(R.string.status_moving)
                    else -> stringResource(R.string.status_stationary)
                }),
                Triple(Icons.Outlined.Brightness6, stringResource(R.string.overview_brightness), snapshot.brightnessPercent?.let { "$it%" } ?: stringResource(R.string.status_unavailable)),
                Triple(Icons.Outlined.Storage, stringResource(R.string.overview_storage_read), snapshot.storageReadSpeedMbps?.let { "$it MB/s" } ?: stringResource(R.string.status_unavailable)),
                Triple(Icons.Outlined.Wifi, stringResource(R.string.overview_wifi_signal), snapshot.wifiRssiDbm?.let { "$it dBm" } ?: stringResource(R.string.status_unavailable))
            )
            if (stackValues) {
                sensorValues.forEach { (icon, label, value) ->
                    SensorValue(icon, label, value, Modifier.fillMaxWidth())
                }
            } else {
                sensorValues.chunked(2).forEach { rowValues ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        rowValues.forEach { (icon, label, value) ->
                            SensorValue(icon, label, value, Modifier.weight(1f))
                        }
                    }
                }
            }
            Text(
                text = stringResource(R.string.overview_storage_average, snapshot.storageAverageReadSpeedMbps ?: 0).takeIf { snapshot.storageAverageReadSpeedMbps != null } ?: stringResource(R.string.overview_storage_average_unknown),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SensorValue(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    modifier: Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Icon(icon, null, Modifier.size(19.dp), tint = MaterialTheme.colorScheme.primary)
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, style = MaterialTheme.typography.labelMediumEmphasized)
        }
    }
}

@Composable
internal fun SecuritySummaryCard(snapshot: OverviewSnapshot) {
    val context = LocalContext.current
    var showUsbDialog by remember { mutableStateOf(false) }
    DevInfoCard(
        level = DevInfoCardLevel.CARD,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.CheckCircle, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.overview_security_title), style = MaterialTheme.typography.titleMediumEmphasized)
            }
            SecurityRow(Icons.Outlined.CheckCircle, stringResource(R.string.security_patch_updated, snapshot.securityPatch ?: stringResource(R.string.status_unknown)), MaterialTheme.colorScheme.primary)
            SecurityRow(Icons.Outlined.Lock, when (snapshot.lockScreenEnabled) {
                true -> stringResource(R.string.security_lock_enabled)
                false -> stringResource(R.string.security_lock_disabled)
                null -> stringResource(R.string.security_lock_unknown)
            }, MaterialTheme.colorScheme.primary)
            Surface(
                onClick = { if (snapshot.usbDebuggingEnabled == true) showUsbDialog = true },
                enabled = snapshot.usbDebuggingEnabled == true,
                color = if (snapshot.usbDebuggingEnabled == true) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                shape = MaterialTheme.shapes.extraSmall,
            ) {
                SecurityRow(Icons.Outlined.ErrorOutline, when (snapshot.usbDebuggingEnabled) {
                    true -> stringResource(R.string.security_usb_enabled)
                    false -> stringResource(R.string.security_usb_disabled)
                    null -> stringResource(R.string.security_usb_unknown)
                }, if (snapshot.usbDebuggingEnabled == true) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant, Modifier.padding(8.dp))
            }
        }
    }
    if (showUsbDialog) {
        DevInfoAlertDialog(
            title = stringResource(R.string.security_usb_dialog_title),
            onDismissRequest = { showUsbDialog = false },
            icon = Icons.Outlined.ErrorOutline,
            iconTint = MaterialTheme.colorScheme.error,
            confirm = DevInfoDialogAction(
                label = stringResource(R.string.security_open_developer_options),
                onClick = {
                    showUsbDialog = false
                    try {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
                    } catch (_: Exception) {
                        // Keep the overview usable when the system settings page is unavailable.
                    }
                },
            ),
            dismiss = DevInfoDialogAction(
                label = stringResource(R.string.cancel),
                onClick = { showUsbDialog = false },
            ),
        ) {
            Text(stringResource(R.string.security_usb_dialog_text))
        }
    }
}

@Composable
private fun SecurityRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, Modifier.size(19.dp), tint = color)
        Text(text, style = MaterialTheme.typography.bodySmall, color = color)
    }
}
