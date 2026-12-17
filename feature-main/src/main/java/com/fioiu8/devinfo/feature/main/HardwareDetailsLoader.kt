/*
 * Copyright (C) 2026 FIOIU8
 *
 * SPDX-License-Identifier: MIT
 */

package com.fioiu8.devinfo.feature.main

import androidx.compose.runtime.Immutable
import com.fioiu8.devinfo.core.model.HardwareDetailsSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Immutable
data class HardwareDetailsUiState(
    val snapshot: HardwareDetailsSnapshot = HardwareDetailsSnapshot(
        cameraAccessAvailable = false,
        sensorAccessAvailable = false,
    ),
    val isLoading: Boolean = false,
    val hasLoaded: Boolean = false,
    val hasError: Boolean = false,
)

/** Loads the static camera and sensor inventory once, with explicit refresh and retry support. */
internal class HardwareDetailsLoader(
    private val collect: suspend () -> HardwareDetailsSnapshot,
) {
    private val mutex = Mutex()
    private val _state = MutableStateFlow(HardwareDetailsUiState())

    val state: StateFlow<HardwareDetailsUiState> = _state.asStateFlow()

    suspend fun load(force: Boolean = false) {
        mutex.withLock {
            if (!force && _state.value.hasLoaded) return@withLock

            _state.update { it.copy(isLoading = true, hasError = false) }
            try {
                val snapshot = collect()
                _state.update { state ->
                    val old = state.snapshot
                    val merged = HardwareDetailsSnapshot(
                        cameras = if (snapshot.cameraAccessAvailable) snapshot.cameras else old.cameras,
                        sensors = if (snapshot.sensorAccessAvailable) snapshot.sensors else old.sensors,
                        cameraAccessAvailable = snapshot.cameraAccessAvailable || old.cameraAccessAvailable,
                        sensorAccessAvailable = snapshot.sensorAccessAvailable || old.sensorAccessAvailable,
                    )
                    state.copy(
                        snapshot = merged,
                        isLoading = false,
                        hasLoaded = merged.cameraAccessAvailable || merged.sensorAccessAvailable,
                        hasError = !snapshot.cameraAccessAvailable || !snapshot.sensorAccessAvailable,
                    )
                }
            } catch (error: CancellationException) {
                _state.update { it.copy(isLoading = false) }
                throw error
            } catch (_: Exception) {
                _state.update { it.copy(isLoading = false, hasError = true) }
            }
        }
    }
}
