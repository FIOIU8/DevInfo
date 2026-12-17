/*
 * Copyright (C) 2026 FIOIU8
 *
 * SPDX-License-Identifier: MIT
 */

package com.fioiu8.devinfo.data

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.fioiu8.devinfo.core.model.CpuUsageReading
import java.lang.ref.WeakReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun cpuSamplingIntervalMs(consecutiveFailures: Int): Long =
    if (consecutiveFailures >= 3) 5_000L else 2_000L

/** 固定频率调度：扣除本次读取耗时，避免读得越慢周期越长的漂移。 */
fun cpuSamplingDelayMs(elapsedMs: Long, consecutiveFailures: Int): Long =
    (cpuSamplingIntervalMs(consecutiveFailures) - elapsedMs).coerceAtLeast(0L)

/** Handler-driven sampler whose scheduled task cannot retain a disposed screen. */
class CpuUsageSampler(private val collector: DeviceInfoCollector) {
    private val handler = Handler(Looper.getMainLooper())

    // 采样会派生 top 子进程并阻塞读取 /proc，必须使用 IO 调度器，
    // 避免饿死线程数有限的 Default 调度器
    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val selfReference = WeakReference(this)
    private var onSample: ((CpuUsageSampleResult) -> Unit)? = null
    private var useRoot = false
    private val lifecycle = CpuSamplerLifecycle()
    @Volatile private var consecutiveFailures = 0
    private var lastDeliveredSequence = 0L
    private val sampleCoordinator = CpuUsageSampleCoordinator(::readCpuUsageReading)

    private val task: Runnable

    init {
        task = object : Runnable {
            override fun run() {
                val sampler = selfReference.get() ?: return
                if (!sampler.lifecycle.isRunning) return
                val runGeneration = sampler.lifecycle.generation
                sampler.scope.launch {
                    val startedAt = SystemClock.uptimeMillis()
                    val sample = sampler.sampleCoordinator.sample(sampler.useRoot)
                    val elapsed = SystemClock.uptimeMillis() - startedAt
                    withContext(Dispatchers.Main.immediate) {
                        if (!sampler.lifecycle.isCurrent(runGeneration)) return@withContext
                        if (sample.sequence > sampler.lastDeliveredSequence) {
                            sampler.lastDeliveredSequence = sample.sequence
                            sampler.deliverSample(sample)
                        }
                        if (sampler.lifecycle.isRunning) {
                            sampler.handler.postDelayed(
                                sampler.task,
                                sampler.nextDelay(sample.reading, elapsed),
                            )
                        }
                    }
                }
            }
        }
    }

    fun start(useRoot: Boolean = false, callback: (CpuUsageSampleResult) -> Unit) {
        stop()
        lifecycle.start()
        this.useRoot = useRoot
        consecutiveFailures = 0
        lastDeliveredSequence = 0L
        onSample = callback
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        handler.post(task)
    }

    /** Returns the latest sample or shares a read already in progress within the sampling interval. */
    suspend fun sampleNow(useRoot: Boolean): CpuUsageSampleResult {
        val runGeneration = lifecycle.generation
        val sample = sampleCoordinator.sample(useRoot)
        withContext(Dispatchers.Main.immediate) {
            if (lifecycle.isCurrent(runGeneration) && sample.sequence > lastDeliveredSequence) {
                lastDeliveredSequence = sample.sequence
                deliverSample(sample)
            }
        }
        return sample
    }

    fun stop() {
        lifecycle.stop()
        useRoot = false
        onSample = null
        lastDeliveredSequence = 0L
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
    }

    private suspend fun readCpuUsageReading(useRoot: Boolean) = collector.readCpuUsageReading(useRoot)

    private fun deliverSample(sample: CpuUsageSampleResult) {
        try {
            onSample?.invoke(sample)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // A callback failure must not end the periodic sampling loop.
        }
    }

    private fun nextDelay(reading: com.fioiu8.devinfo.core.model.CpuUsageReading, elapsedMs: Long): Long {
        if (reading.overallUsage == null && reading.coreMetrics.none { it.usagePercent != null }) {
            consecutiveFailures++
        } else {
            consecutiveFailures = 0
        }
        return cpuSamplingDelayMs(elapsedMs, consecutiveFailures)
    }

}
