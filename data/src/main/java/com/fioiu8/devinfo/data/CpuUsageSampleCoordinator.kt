/*
 * Copyright (C) 2026 FIOIU8
 *
 * SPDX-License-Identifier: MIT
 */

package com.fioiu8.devinfo.data

import com.fioiu8.devinfo.core.model.CpuUsageReading
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One CPU reading shared by the periodic monitor and explicit refresh requests. */
data class CpuUsageSampleResult(
    val sequence: Long,
    val sampledAtUptimeMillis: Long,
    val reading: CpuUsageReading,
)

/** Serializes CPU reads and reuses one result throughout the normal sampling interval. */
internal class CpuUsageSampleCoordinator(
    private val readCpuUsageReading: suspend (Boolean) -> CpuUsageReading,
    private val clockMillis: () -> Long = { System.nanoTime() / NANOS_PER_MILLISECOND },
    private val cacheWindowMillis: Long = CPU_USAGE_CACHE_WINDOW_MS,
) {
    private val mutex = Mutex()
    private var nextSequence = 0L
    private var cachedRootMode: Boolean? = null
    private var cachedResult: CpuUsageSampleResult? = null
    private var completedAtMillis = 0L

    init {
        require(cacheWindowMillis > 0L)
    }

    suspend fun sample(useRoot: Boolean): CpuUsageSampleResult {
        val requestedAt = clockMillis()
        return mutex.withLock {
            cachedResult?.let { cached ->
                val age = requestedAt - cached.sampledAtUptimeMillis
                val isRecent = age >= 0L && age < cacheWindowMillis
                // Requests queued during a slow read share its result even if it outlasted the cache window.
                if (cachedRootMode == useRoot && (isRecent || requestedAt <= completedAtMillis)) {
                    return@withLock cached
                }
            }

            val sampledAt = clockMillis()
            val reading = readCpuUsageWithRootFallback(useRoot, readCpuUsageReading)
            CpuUsageSampleResult(
                sequence = ++nextSequence,
                sampledAtUptimeMillis = sampledAt,
                reading = reading,
            ).also {
                cachedRootMode = useRoot
                cachedResult = it
                completedAtMillis = clockMillis()
            }
        }
    }
}

internal suspend fun readCpuUsageWithRootFallback(
    useRoot: Boolean,
    readCpuUsageReading: suspend (Boolean) -> CpuUsageReading,
): CpuUsageReading {
    return try {
        if (!useRoot) {
            readCpuUsageReading(false)
        } else {
            val rooted = try {
                readCpuUsageReading(true)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                CpuUsageReading(emptyList(), null)
            }
            if (rooted.coreMetrics.isNotEmpty() || rooted.overallUsage != null) {
                rooted
            } else {
                readCpuUsageReading(false)
            }
        }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        CpuUsageReading(emptyList(), null)
    }
}

private const val CPU_USAGE_CACHE_WINDOW_MS = 2_000L
private const val NANOS_PER_MILLISECOND = 1_000_000L
