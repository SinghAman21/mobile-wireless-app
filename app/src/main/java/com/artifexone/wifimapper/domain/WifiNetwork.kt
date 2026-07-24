package com.artifexone.wifimapper.domain

enum class Band(val label: String) { GHZ_2_4("2.4 GHz"), GHZ_5("5 GHz"), GHZ_6("6 GHz"), UNKNOWN("?") }

enum class SignalQuality(val label: String) {
    EXCELLENT("Excellent"), GOOD("Good"), FAIR("Fair"), WEAK("Weak");

    companion object {
        fun fromRssi(rssi: Int): SignalQuality = when {
            rssi >= -55 -> EXCELLENT
            rssi >= -67 -> GOOD
            rssi >= -75 -> FAIR
            else -> WEAK
        }
    }
}

/** A single visible access point, normalized from ScanResult. */
data class WifiNetwork(
    val ssid: String,          // empty for hidden networks
    val bssid: String,
    val rssi: Int,             // dBm
    val frequencyMhz: Int,
    val channel: Int,          // -1 if unknown
    val band: Band,
    val channelWidthMhz: Int,  // 20/40/80/160/320, -1 if unknown
) {
    val quality: SignalQuality get() = SignalQuality.fromRssi(rssi)
    val displaySsid: String get() = ssid.ifBlank { "<hidden>" }

    /** 0f..1f for signal bars: map -90..-40 dBm linearly. */
    val signalFraction: Float
        get() = ((rssi + 90) / 50f).coerceIn(0f, 1f)
}
