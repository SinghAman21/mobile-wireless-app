package com.artifexone.wifimapper.data.wifi

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.artifexone.wifimapper.domain.WifiNetwork
import com.artifexone.wifimapper.util.ChannelUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ScanState(
    val networks: List<WifiNetwork> = emptyList(),
    val lastUpdatedMs: Long? = null,        // wall-clock millis of last result set
    val isScanning: Boolean = false,
    val throttled: Boolean = false,         // last startScan() was rejected (OS throttling)
    val wifiEnabled: Boolean = true,
)

/**
 * Wraps WifiManager scanning with throttle awareness.
 *
 * Android throttles foreground apps to ~4 startScan() calls per 2 minutes.
 * We therefore (a) never auto-request more often than [MIN_SCAN_INTERVAL_MS],
 * (b) always keep the last cached results, and (c) surface a `throttled` flag
 * instead of silently failing when startScan() returns false.
 */
class WifiScanner(private val context: Context) {

    companion object {
        // 35s keeps us safely under 4 scans / 2 min even with a manual refresh mixed in.
        const val MIN_SCAN_INTERVAL_MS = 35_000L
    }

    private val wifiManager =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    private val _state = MutableStateFlow(ScanState())
    val state: StateFlow<ScanState> = _state.asStateFlow()

    private var lastScanRequestElapsed = 0L
    private var receiverRegistered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            if (intent.action == WifiManager.SCAN_RESULTS_AVAILABLE_ACTION) {
                readResults()
            }
        }
    }

    fun start() {
        if (!receiverRegistered) {
            ContextCompat.registerReceiver(
                context.applicationContext,
                receiver,
                IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            receiverRegistered = true
        }
        readResults() // show whatever the OS already has cached
    }

    fun stop() {
        if (receiverRegistered) {
            runCatching { context.applicationContext.unregisterReceiver(receiver) }
            receiverRegistered = false
        }
    }

    private fun hasScanPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val nearby = if (Build.VERSION.SDK_INT >= 33) {
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.NEARBY_WIFI_DEVICES
            ) == PackageManager.PERMISSION_GRANTED
        } else true
        return fine && nearby
    }

    /**
     * Request a fresh scan. Returns false when skipped (permission missing,
     * called too soon, or rejected by the OS throttler).
     */
    fun requestScan(force: Boolean = false): Boolean {
        if (!hasScanPermission()) return false
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastScanRequestElapsed < MIN_SCAN_INTERVAL_MS) return false
        lastScanRequestElapsed = now

        _state.value = _state.value.copy(
            isScanning = true,
            wifiEnabled = wifiManager.isWifiEnabled
        )
        @Suppress("DEPRECATION")
        val accepted = wifiManager.startScan()
        if (!accepted) {
            // OS refused: almost always scan throttling. Keep cached results.
            _state.value = _state.value.copy(isScanning = false, throttled = true)
        }
        return accepted
    }

    private fun readResults() {
        if (!hasScanPermission()) return
        val results: List<ScanResult> = try {
            @Suppress("MissingPermission")
            wifiManager.scanResults ?: emptyList()
        } catch (se: SecurityException) {
            emptyList()
        }
        val networks = results.mapNotNull { r ->
            val bssid = r.BSSID ?: return@mapNotNull null
            val ssid: String = if (Build.VERSION.SDK_INT >= 33) {
                r.wifiSsid?.toString()?.trim('"') ?: ""
            } else {
                @Suppress("DEPRECATION") (r.SSID ?: "")
            }
            WifiNetwork(
                ssid = ssid,
                bssid = bssid,
                rssi = r.level,
                frequencyMhz = r.frequency,
                channel = ChannelUtils.channelOf(r.frequency),
                band = ChannelUtils.bandOf(r.frequency),
                channelWidthMhz = when (r.channelWidth) {
                    ScanResult.CHANNEL_WIDTH_20MHZ -> 20
                    ScanResult.CHANNEL_WIDTH_40MHZ -> 40
                    ScanResult.CHANNEL_WIDTH_80MHZ, ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> 80
                    ScanResult.CHANNEL_WIDTH_160MHZ -> 160
                    else -> -1
                }
            )
        }.sortedByDescending { it.rssi }

        _state.value = _state.value.copy(
            networks = networks,
            lastUpdatedMs = System.currentTimeMillis(),
            isScanning = false,
            throttled = false,
            wifiEnabled = wifiManager.isWifiEnabled
        )
    }
}
