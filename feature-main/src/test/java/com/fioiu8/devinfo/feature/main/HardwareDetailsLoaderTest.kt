/*
 * Copyright (C) 2026 FIOIU8
 *
 * SPDX-License-Identifier: MIT
 */

package com.fioiu8.devinfo.feature.main

import com.fioiu8.devinfo.core.model.CameraHardwareInfo
import com.fioiu8.devinfo.core.model.HardwareDetailsSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HardwareDetailsLoaderTest {

    @Test
    fun `first load succeeds and later page entries reuse the snapshot`() = runBlocking {
        var loadCount = 0
        val loader = HardwareDetailsLoader {
            loadCount++
            LOADED_SNAPSHOT
        }

        loader.load()
        loader.load()

        assertEquals(1, loadCount)
        assertEquals(LOADED_SNAPSHOT, loader.state.value.snapshot)
        assertTrue(loader.state.value.hasLoaded)
        assertFalse(loader.state.value.isLoading)
    }

    @Test
    fun `manual refresh reloads the hardware snapshot`() = runBlocking {
        var loadCount = 0
        val loader = HardwareDetailsLoader {
            loadCount++
            LOADED_SNAPSHOT.copy(cameraAccessAvailable = loadCount > 1)
        }

        loader.load()
        loader.load(force = true)

        assertEquals(2, loadCount)
        assertTrue(loader.state.value.snapshot.cameraAccessAvailable)
        assertTrue(loader.state.value.hasLoaded)
    }

    @Test
    fun `failed refresh keeps the last successful snapshot and exposes retry state`() = runBlocking {
        var loadCount = 0
        val loader = HardwareDetailsLoader {
            loadCount++
            if (loadCount == 1) LOADED_SNAPSHOT else error("sensor service unavailable")
        }

        loader.load()
        loader.load(force = true)

        assertEquals(LOADED_SNAPSHOT, loader.state.value.snapshot)
        assertTrue(loader.state.value.hasLoaded)
        assertTrue(loader.state.value.hasError)
        assertFalse(loader.state.value.isLoading)
    }

    @Test
    fun `unavailable camera list keeps cached camera data until a successful retry`() = runBlocking {
        val camera = CameraHardwareInfo(
            id = "0",
            characteristicsAvailable = false,
            lensFacing = null,
            focalLengthsMm = emptyList(),
            physicalWidthMm = null,
            physicalHeightMm = null,
            pixelWidth = null,
            pixelHeight = null,
            sensorOrientationDegrees = null,
        )
        val original = LOADED_SNAPSHOT.copy(cameras = listOf(camera))
        val missedCamera = LOADED_SNAPSHOT.copy(cameraAccessAvailable = false)
        val availableEmptyList = LOADED_SNAPSHOT
        val results = listOf(original, missedCamera, availableEmptyList).iterator()
        val loader = HardwareDetailsLoader { results.next() }

        loader.load()
        loader.load(force = true)

        assertEquals(original, loader.state.value.snapshot)
        assertTrue(loader.state.value.hasError)

        loader.load(force = true)

        assertEquals(availableEmptyList, loader.state.value.snapshot)
        assertFalse(loader.state.value.hasError)
    }

    @Test
    fun `retry after initial failure loads and clears the error`() = runBlocking {
        var loadCount = 0
        val loader = HardwareDetailsLoader {
            loadCount++
            if (loadCount == 1) error("camera service unavailable")
            LOADED_SNAPSHOT
        }

        loader.load()
        assertTrue(loader.state.value.hasError)
        loader.load(force = true)

        assertEquals(2, loadCount)
        assertTrue(loader.state.value.hasLoaded)
        assertFalse(loader.state.value.hasError)
        assertEquals(LOADED_SNAPSHOT, loader.state.value.snapshot)
    }

    @Test
    fun `concurrent first loads are coalesced`() = runBlocking {
        var loadCount = 0
        val loader = HardwareDetailsLoader {
            loadCount++
            LOADED_SNAPSHOT
        }

        coroutineScope {
            val first = async { loader.load() }
            val second = async { loader.load() }
            first.await()
            second.await()
        }

        assertEquals(1, loadCount)
    }

    @Test
    fun `cancellation resets loading state and propagates`() = runBlocking {
        val loader = HardwareDetailsLoader {
            throw CancellationException("cancelled")
        }

        val cancelled = runCatching { loader.load() }

        assertTrue(cancelled.exceptionOrNull() is CancellationException)
        assertFalse(loader.state.value.isLoading)
        assertFalse(loader.state.value.hasError)
    }

    private companion object {
        val LOADED_SNAPSHOT = HardwareDetailsSnapshot(
            cameras = emptyList(),
            sensors = emptyList(),
            cameraAccessAvailable = true,
            sensorAccessAvailable = true,
        )
    }
}
