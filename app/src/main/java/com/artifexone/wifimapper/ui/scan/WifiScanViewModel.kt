package com.artifexone.wifimapper.ui.scan

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.artifexone.wifimapper.data.wifi.ScanState
import com.artifexone.wifimapper.data.wifi.WifiScanner
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Shared by Scanner + Channels tabs (and used for survey sampling).
 * Owns the auto-refresh loop, paced to respect OS scan throttling.
 */
class WifiScanViewModel(app: Application) : AndroidViewModel(app) {

    private val scanner = WifiScanner(app)
    val state: StateFlow<ScanState> = scanner.state

    private var refreshJob: Job? = null

    fun onStart() {
        scanner.start()
        if (refreshJob?.isActive != true) {
            refreshJob = viewModelScope.launch {
                while (isActive) {
                    scanner.requestScan()
                    delay(WifiScanner.MIN_SCAN_INTERVAL_MS)
                }
            }
        }
    }

    fun onStop() {
        refreshJob?.cancel()
        refreshJob = null
        scanner.stop()
    }

    /** Manual refresh button: bypasses our own pacing, but the OS may still throttle. */
    fun refreshNow() {
        scanner.requestScan(force = true)
    }

    override fun onCleared() {
        scanner.stop()
    }
}
