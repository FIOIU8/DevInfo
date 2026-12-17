/*
 * Copyright (C) 2026 FIOIU8
 *
 * SPDX-License-Identifier: MIT
 */

package com.fioiu8.devinfo.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CpuSamplerLifecycleTest {

    @Test
    fun `stop invalidates work from the active sampling generation`() {
        val lifecycle = CpuSamplerLifecycle()
        val firstGeneration = lifecycle.start()

        assertTrue(lifecycle.isCurrent(firstGeneration))
        lifecycle.stop()

        assertFalse(lifecycle.isRunning)
        assertFalse(lifecycle.isCurrent(firstGeneration))
    }

    @Test
    fun `restart accepts new work and rejects callbacks from the previous run`() {
        val lifecycle = CpuSamplerLifecycle()
        val firstGeneration = lifecycle.start()
        lifecycle.stop()
        val secondGeneration = lifecycle.start()

        assertTrue(secondGeneration > firstGeneration)
        assertTrue(lifecycle.isCurrent(secondGeneration))
        assertFalse(lifecycle.isCurrent(firstGeneration))
    }
}
