/*
 * Copyright (C) 2026 FIOIU8
 *
 * SPDX-License-Identifier: MIT
 */

package com.fioiu8.devinfo.data

/** Invalidates callbacks from earlier monitoring runs when sampling stops or restarts. */
internal class CpuSamplerLifecycle {
    @Volatile private var currentGeneration = 0L
    @Volatile private var running = false

    val generation: Long
        get() = currentGeneration

    val isRunning: Boolean
        get() = running

    @Synchronized
    fun start(): Long {
        currentGeneration++
        running = true
        return currentGeneration
    }

    @Synchronized
    fun stop() {
        running = false
        currentGeneration++
    }

    fun isCurrent(generation: Long): Boolean = running && currentGeneration == generation
}
