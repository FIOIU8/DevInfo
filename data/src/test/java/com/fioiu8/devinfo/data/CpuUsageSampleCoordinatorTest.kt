/*
 * Copyright (C) 2026 FIOIU8
 *
 * SPDX-License-Identifier: MIT
 */

package com.fioiu8.devinfo.data

import com.fioiu8.devinfo.core.model.CpuCoreMetric
import com.fioiu8.devinfo.core.model.CpuUsageReading
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.coroutineScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class CpuUsageSampleCoordinatorTest {

    @Test
    fun `concurrent requests share one CPU reading`() = runBlocking {
        var readCount = 0
        val coordinator = CpuUsageSampleCoordinator(
            readCpuUsageReading = {
                readCount++
                delay(30L)
                CPU_READING
            },
            clockMillis = { 1_000L },
        )

        val results = coroutineScope {
            val first = async { coordinator.sample(useRoot = false) }
            val second = async { coordinator.sample(useRoot = false) }
            listOf(first.await(), second.await())
        }

        assertEquals(1, readCount)
        assertEquals(results[0].sequence, results[1].sequence)
        assertSame(results[0], results[1])
    }

    @Test
    fun `reuses a reading only inside the cache window`() = runBlocking {
        var now = 1_000L
        var readCount = 0
        val coordinator = CpuUsageSampleCoordinator(
            readCpuUsageReading = {
                readCount++
                CPU_READING
            },
            clockMillis = { now },
            cacheWindowMillis = 2_000L,
        )

        val first = coordinator.sample(useRoot = false)
        now = 2_999L
        val recent = coordinator.sample(useRoot = false)
        now = 3_000L
        val expired = coordinator.sample(useRoot = false)

        assertEquals(first.sequence, recent.sequence)
        assertEquals(first.sequence + 1L, expired.sequence)
        assertEquals(2, readCount)
    }

    @Test
    fun `request queued during a slow read shares it even after the cache window`() = runBlocking {
        var now = 1_000L
        var readCount = 0
        val completeRead = CompletableDeferred<Unit>()
        val coordinator = CpuUsageSampleCoordinator(
            readCpuUsageReading = {
                readCount++
                completeRead.await()
                CPU_READING
            },
            clockMillis = { now },
        )

        val first = async(start = CoroutineStart.UNDISPATCHED) { coordinator.sample(useRoot = false) }
        now = 4_000L
        val queued = async(start = CoroutineStart.UNDISPATCHED) { coordinator.sample(useRoot = false) }
        now = 5_000L
        completeRead.complete(Unit)

        assertSame(first.await(), queued.await())
        assertEquals(1, readCount)
        now = 5_001L
        coordinator.sample(useRoot = false)
        assertEquals(2, readCount)
    }

    @Test
    fun `root read failure falls back to the regular proc reader`() = runBlocking {
        val requestedModes = mutableListOf<Boolean>()
        val result = readCpuUsageWithRootFallback(useRoot = true) { useRoot ->
            requestedModes += useRoot
            if (useRoot) error("Root reader unavailable") else CPU_READING
        }

        assertEquals(listOf(true, false), requestedModes)
        assertEquals(CPU_READING, result)
    }

    @Test
    fun `cancellation releases the coordinator and does not cache a partial read`() = runBlocking {
        val firstReadStarted = CompletableDeferred<Unit>()
        var readCount = 0
        val coordinator = CpuUsageSampleCoordinator(
            readCpuUsageReading = {
                readCount++
                if (readCount == 1) {
                    firstReadStarted.complete(Unit)
                    awaitCancellation()
                }
                CPU_READING
            },
            clockMillis = { 1_000L },
        )

        val cancelledRead = async { coordinator.sample(useRoot = false) }
        firstReadStarted.await()
        cancelledRead.cancelAndJoin()
        val recovered = coordinator.sample(useRoot = false)

        assertEquals(2, readCount)
        assertEquals(1L, recovered.sequence)
        assertEquals(CPU_READING, recovered.reading)
    }

    private companion object {
        val CPU_READING = CpuUsageReading(
            coreMetrics = listOf(CpuCoreMetric(index = 0, frequency = "1 GHz", usagePercent = 25f)),
            overallUsage = 25f,
        )
    }
}
