/*
 * Copyright (C) 2026 FIOIU8
 *
 * SPDX-License-Identifier: MIT
 */

package com.fioiu8.devinfo.feature.main

import com.fioiu8.devinfo.data.CpuUsageSampleResult

/** Rejects a CPU sample already applied by either refresh or periodic monitoring. */
internal class CpuUsageSampleSequenceGate {
    private var lastAppliedSequence = 0L

    @Synchronized
    fun shouldApply(sample: CpuUsageSampleResult): Boolean {
        if (sample.sequence <= lastAppliedSequence) return false
        lastAppliedSequence = sample.sequence
        return true
    }
}
