/*
 * Copyright (C) 2026 FIOIU8
 *
 * SPDX-License-Identifier: MIT
 */

package com.fioiu8.devinfo.data

import com.fioiu8.devinfo.core.cpu.CPU_USAGE_SAMPLE_DELAY_MS
import com.fioiu8.devinfo.core.cpu.CpuTimes
import com.fioiu8.devinfo.core.cpu.CpuUptimeTimes
import com.fioiu8.devinfo.core.cpu.calculateCpuUsageFromUptime
import com.fioiu8.devinfo.core.cpu.formatCpuFrequency
import com.fioiu8.devinfo.core.cpu.parseCpuIndexes
import com.fioiu8.devinfo.core.cpu.parseCpuTimes
import com.fioiu8.devinfo.core.cpu.parseCpuUptime
import com.fioiu8.devinfo.core.cpu.parseTopCpuUsage
import com.fioiu8.devinfo.core.model.CpuCoreMetric
import com.fioiu8.devinfo.core.model.CpuUsageReading
import com.fioiu8.devinfo.core.root.ROOT_AUTHORIZATION_TIMEOUT_MS
import com.fioiu8.devinfo.core.root.ROOT_PROBE_COMMAND
import com.fioiu8.devinfo.core.root.RootAccess
import com.fioiu8.devinfo.core.root.parseRootProbe
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/** Reads CPU counters, frequencies, and optional Root-backed metrics. */
internal class CpuMetricsCollector {
    private val whitespaceSplitRegex = Regex("\\s+")
    private val cpuPolicyDirPattern = Regex("policy\\d+")

    /** CPU topology remains stable during a process lifetime, so frequency paths are cached. */
    private val cpuFrequencyPathsCache = HashMap<Int, List<String>>()

    private val cpuIndexes: List<Int> by lazy { computeCpuIndexes() }

    fun getCpuFrequency(): String? = readFrequency(*cpuFrequencyPaths(0).toTypedArray())

    suspend fun getCpuCoreMetrics(): List<CpuCoreMetric> = readCpuUsageReading().coreMetrics

    /** Reads one `/proc/stat` pair for both per-core and overall usage. */
    suspend fun readCpuUsageReading(useRoot: Boolean = false): CpuUsageReading {
        return try {
            if (useRoot) {
                val first = readCpuStatSampleWithRoot()
                    ?: return CpuUsageReading(emptyList(), null)
                delay(CPU_USAGE_SAMPLE_DELAY_MS)
                buildCpuReading(first, readCpuStatSampleWithRoot(), fallbackToTopology = false)
            } else {
                val first = readCpuStatSample()
                val firstUptime = if (first == null) readCpuUptime() else null
                if (first == null && firstUptime == null) {
                    return CpuUsageReading(emptyList(), readCpuUsageFromTop())
                }
                delay(CPU_USAGE_SAMPLE_DELAY_MS)
                if (first != null) {
                    buildCpuReading(first, readCpuStatSample(), fallbackToTopology = true)
                } else {
                    val secondUptime = readCpuUptime()
                    CpuUsageReading(
                        coreMetrics = emptyList(),
                        overallUsage = if (firstUptime != null && secondUptime != null) {
                            calculateCpuUsageFromUptime(
                                first = firstUptime,
                                second = secondUptime,
                                cpuCount = cpuIndexes.size.coerceAtLeast(1)
                            )
                        } else {
                            null
                        }
                    )
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            CpuUsageReading(emptyList(), null)
        }
    }

    private fun buildCpuReading(
        first: CpuStatSample,
        second: CpuStatSample?,
        fallbackToTopology: Boolean,
    ): CpuUsageReading {
        if (second == null) {
            return CpuUsageReading(if (fallbackToTopology) getCpuCoreTopologyMetrics() else emptyList(), null)
        }
        val indexes = (first.perCore.keys + second.perCore.keys).toSortedSet()
        val metrics = indexes.map { index ->
            CpuCoreMetric(
                index = index,
                frequency = getCpuCoreFrequency(index),
                usagePercent = cpuUsagePercent(first.perCore[index], second.perCore[index])
            )
        }
        return CpuUsageReading(
            coreMetrics = metrics.ifEmpty {
                if (fallbackToTopology) getCpuCoreTopologyMetrics() else emptyList()
            },
            overallUsage = cpuUsagePercent(first.total, second.total)
        )
    }

    private fun cpuUsagePercent(first: CpuTimes?, second: CpuTimes?): Float? {
        if (first == null || second == null) return null
        val totalDelta = second.total - first.total
        val idleDelta = second.idle - first.idle
        return if (totalDelta <= 0L) {
            null
        } else {
            ((totalDelta - idleDelta).toFloat() / totalDelta * 100f).coerceIn(0f, 100f)
        }
    }

    private data class CpuStatSample(
        val perCore: Map<Int, CpuTimes>,
        val total: CpuTimes?,
    )

    private fun readCpuStatSample(): CpuStatSample? = parseCpuStatLines(readLines("/proc/stat"))

    private fun readCpuStatSampleWithRoot(): CpuStatSample? =
        parseCpuStatLines(readLinesWithRoot("/proc/stat"))

    private fun parseCpuStatLines(lines: List<String>): CpuStatSample? {
        if (lines.isEmpty()) return null
        val perCore = mutableMapOf<Int, CpuTimes>()
        var total: CpuTimes? = null
        for (line in lines) {
            val parts = line.trim().split(whitespaceSplitRegex)
            val label = parts.firstOrNull() ?: continue
            if (label == "cpu") {
                total = parseCpuTimes(parts.drop(1))
                continue
            }
            if (!label.startsWith("cpu")) continue
            val index = label.removePrefix("cpu").toIntOrNull() ?: continue
            parseCpuTimes(parts.drop(1))?.let { perCore[index] = it }
        }
        return if (perCore.isEmpty() && total == null) null else CpuStatSample(perCore, total)
    }

    /** Requests one Root authorization round trip and remains cancellable while it waits. */
    suspend fun requestRootAccess(timeoutMs: Long = ROOT_AUTHORIZATION_TIMEOUT_MS): RootAccess {
        val process = spawnSu(ROOT_PROBE_COMMAND)
            ?: return parseRootProbe(spawnFailed = true, timedOut = false, exitCode = -1, output = "")

        val lines = mutableListOf<String>()
        val readerDone = CountDownLatch(1)
        startOutputDrain(process, lines, readerDone)

        return try {
            val exited = awaitExitCancellable(process, timeoutMs)
            if (exited) readerDone.await(READER_DRAIN_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            parseRootProbe(
                spawnFailed = false,
                timedOut = !exited,
                exitCode = if (exited) process.exitValue() else -1,
                output = synchronized(lines) { lines.joinToString("\n") },
            )
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }

    private suspend fun awaitExitCancellable(process: Process, timeoutMs: Long): Boolean =
        withContext(Dispatchers.IO) {
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
            var exited = false
            while (!exited) {
                val remainingMs = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime())
                if (remainingMs <= 0L) break
                if (process.waitFor(minOf(PROCESS_POLL_INTERVAL_MS, remainingMs), TimeUnit.MILLISECONDS)) {
                    exited = true
                } else {
                    coroutineContext.ensureActive()
                }
            }
            exited
        }

    private data class SuRunResult(
        val spawnFailed: Boolean,
        val timedOut: Boolean,
        val exitCode: Int,
        val lines: List<String>,
    )

    private fun runSu(command: String, timeoutMs: Long): SuRunResult {
        val process = spawnSu(command)
            ?: return SuRunResult(spawnFailed = true, timedOut = false, exitCode = -1, lines = emptyList())

        val lines = mutableListOf<String>()
        val readerDone = CountDownLatch(1)
        val readerThread = startOutputDrain(process, lines, readerDone)
        return try {
            if (!process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) {
                process.destroyForcibly()
                readerThread.interrupt()
                SuRunResult(false, true, -1, synchronized(lines) { lines.toList() })
            } else {
                readerDone.await(READER_DRAIN_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                SuRunResult(false, false, process.exitValue(), synchronized(lines) { lines.toList() })
            }
        } catch (_: Exception) {
            SuRunResult(false, false, -1, emptyList())
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }

    private fun spawnSu(command: String): Process? = try {
        ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
    } catch (_: Exception) {
        null
    }

    private fun startOutputDrain(
        process: Process,
        lines: MutableList<String>,
        done: CountDownLatch,
    ): Thread = Thread {
        try {
            process.inputStream.bufferedReader().useLines { output ->
                output.forEach { line ->
                    synchronized(lines) {
                        if (lines.size < MAX_ROOT_OUTPUT_LINES) lines += line
                    }
                }
            }
        } catch (_: Exception) {
            // Process termination can close the stream while output is being drained.
        } finally {
            done.countDown()
        }
    }.apply {
        isDaemon = true
        start()
    }

    suspend fun getCpuCoreMetricsWithRoot(): List<CpuCoreMetric> =
        readCpuUsageReading(useRoot = true).coreMetrics

    private fun readLinesWithRoot(path: String): List<String> = runSu("cat $path", ROOT_COMMAND_TIMEOUT_MS).lines

    fun getGpuFrequency(): String? = readFrequency(
        "/sys/class/kgsl/kgsl-3d0/gpuclk",
        "/sys/class/devfreq/1c00000.qcom,kgsl-3d0/cur_freq",
        "/sys/class/devfreq/mali/cur_freq",
        "/sys/devices/platform/17000000.gpu/devfreq/17000000.gpu/cur_freq"
    )

    suspend fun getCpuUsagePercent(): Float? = readCpuUsageReading().overallUsage

    fun getGpuUsagePercent(): Float? = readFirstLine(
        "/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage",
        "/sys/class/devfreq/1c00000.qcom,kgsl-3d0/load",
        "/sys/class/devfreq/mali/load"
    )?.removeSuffix("%")?.toFloatOrNull()?.coerceIn(0f, 100f)

    private fun readFrequency(vararg paths: String): String? {
        val raw = readFirstLine(*paths)?.toLongOrNull() ?: return null
        return formatCpuFrequency(raw)
    }

    private fun getCpuCoreFrequency(index: Int): String? = readFrequency(*cpuFrequencyPaths(index).toTypedArray())

    private fun cpuFrequencyPaths(index: Int): List<String> = synchronized(cpuFrequencyPathsCache) {
        cpuFrequencyPathsCache.getOrPut(index) { buildCpuFrequencyPaths(index) }
    }

    private fun buildCpuFrequencyPaths(index: Int): List<String> = buildList {
        add("/sys/devices/system/cpu/cpu${index}/cpufreq/scaling_cur_freq")
        add("/sys/devices/system/cpu/cpu${index}/cpufreq/cpuinfo_cur_freq")

        val policyRoot = File("/sys/devices/system/cpu/cpufreq")
        policyRoot.listFiles()
            ?.filter { it.name.matches(cpuPolicyDirPattern) }
            ?.sortedBy { it.name }
            ?.forEach { policy ->
                val related = readFirstLine(
                    File(policy, "related_cpus").path,
                    File(policy, "affected_cpus").path
                )
                if (parseCpuIndexes(related).contains(index)) {
                    add(File(policy, "scaling_cur_freq").path)
                    add(File(policy, "cpuinfo_cur_freq").path)
                }
            }
    }

    private fun getCpuCoreTopologyMetrics(): List<CpuCoreMetric> = cpuIndexes.map { index ->
        CpuCoreMetric(index = index, frequency = getCpuCoreFrequency(index), usagePercent = null)
    }

    private fun computeCpuIndexes(): List<Int> = parseCpuIndexes(
        readFirstLine("/sys/devices/system/cpu/online")
            ?: readFirstLine("/sys/devices/system/cpu/present")
    ).ifEmpty {
        runCatching {
            File("/sys/devices/system/cpu")
                .listFiles()
                ?.mapNotNull { it.name.removePrefix("cpu").toIntOrNull() }
                ?.sorted()
                .orEmpty()
        }.getOrDefault(emptyList())
    }.ifEmpty {
        (0 until Runtime.getRuntime().availableProcessors().coerceAtLeast(1)).toList()
    }

    private fun readFirstLine(vararg paths: String): String? = paths.firstNotNullOfOrNull { path ->
        runCatching { File(path).bufferedReader().use { it.readLine() } }
            .getOrNull()
            ?.trim()
            ?.takeIf { it.isNotBlank() }
    }

    private fun readLines(path: String): List<String> = runCatching {
        File(path).bufferedReader().useLines { it.toList() }
    }.getOrDefault(emptyList())

    private fun readCpuUptime(): CpuUptimeTimes? = parseCpuUptime(readFirstLine("/proc/uptime"))

    private fun readCpuUsageFromTop(): Float? = runCatching {
        val process = ProcessBuilder("top", "-b", "-n", "1", "-m", "1")
            .redirectErrorStream(true)
            .start()
        try {
            if (!process.waitFor(TOP_COMMAND_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                process.destroyForcibly()
                return@runCatching null
            }
            process.inputStream.bufferedReader().useLines { lines ->
                lines.mapNotNull(::parseTopCpuUsage).firstOrNull { it > 0f }
            }
        } finally {
            process.destroy()
        }
    }.getOrNull()

    private companion object {
        const val TOP_COMMAND_TIMEOUT_MS = 1_500L
        const val ROOT_COMMAND_TIMEOUT_MS = 5_000L
        const val READER_DRAIN_TIMEOUT_MS = 1_000L
        const val PROCESS_POLL_INTERVAL_MS = 100L
        const val MAX_ROOT_OUTPUT_LINES = 512
    }
}
