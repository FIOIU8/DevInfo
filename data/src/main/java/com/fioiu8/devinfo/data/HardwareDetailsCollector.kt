/*
 * Copyright (C) 2026 FIOIU8
 *
 * SPDX-License-Identifier: MIT
 */

package com.fioiu8.devinfo.data

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.util.Size
import com.fioiu8.devinfo.core.model.CameraHardwareInfo
import com.fioiu8.devinfo.core.model.HardwareDetailsSnapshot
import com.fioiu8.devinfo.core.model.SensorHardwareInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Collects static camera and sensor details only when the detail page needs them. */
internal class HardwareDetailsCollector(private val context: Context) {

    suspend fun collect(): HardwareDetailsSnapshot = withContext(Dispatchers.IO) {
        val cameraIds = runCatching {
            (context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager)?.cameraIdList?.toList()
        }.getOrNull()
        val sensors = runCatching {
            (context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager)
                ?.getSensorList(Sensor.TYPE_ALL)
        }.getOrNull()
        collect(cameraIds, sensors)
    }

    suspend fun collect(session: DeviceInfoCollector.CollectionSession): HardwareDetailsSnapshot =
        withContext(Dispatchers.IO) {
            collect(session.cameraIds, session.sensorList)
        }

    private fun collect(cameraIds: List<String>?, sensorList: List<Sensor>?): HardwareDetailsSnapshot {
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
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
        val sensors = sensorList.orEmpty().map { sensor ->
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
        return HardwareDetailsSnapshot(
            cameras = cameras,
            sensors = sensors,
            cameraAccessAvailable = cameraIds != null,
            sensorAccessAvailable = sensorList != null
        )
    }
}
