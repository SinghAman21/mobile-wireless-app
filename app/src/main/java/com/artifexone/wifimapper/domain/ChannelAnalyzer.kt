package com.artifexone.wifimapper.domain

import com.artifexone.wifimapper.util.ChannelUtils

/**
 * Pure, Android-free channel-congestion analysis for a set of visible access points.
 *
 * All computation lives here so it can be unit-tested on the JVM. The UI layer only
 * renders the immutable [ChannelAnalysis] this produces.
 */
object ChannelAnalyzer {

    /** The 2.4 GHz channels we analyse. Channel 14 is Japan-only and intentionally excluded. */
    val CHANNELS_2_4: IntRange = 1..13

    /** The three classic non-overlapping 2.4 GHz channels; a recommendation is one of these. */
    val NON_OVERLAPPING_2_4: List<Int> = listOf(1, 6, 11)

    /** Per-channel congestion figures for a single 2.4 GHz channel. */
    data class ChannelStat(
        val channel: Int,
        /** APs whose *primary* channel is exactly this channel. */
        val apCount: Int,
        /** APs whose signal overlaps this channel (includes the primary-channel APs). */
        val overlappingApCount: Int,
        /**
         * Weighted interference score: every overlapping AP contributes its signal weight,
         * so a strong nearby AP counts far more than a distant faint one. Higher = worse.
         */
        val congestionScore: Int,
    )

    /** A recommendation drawn from the non-overlapping channels. */
    data class Recommendation(
        val channel: Int,
        val congestionScore: Int,
        val overlappingApCount: Int,
    )

    /** Complete analysis result for one scan. */
    data class ChannelAnalysis(
        val stats2_4: List<ChannelStat>,
        val recommendation: Recommendation?,
        /** channel -> APs on that channel, channels ascending. */
        val occupancy5: Map<Int, List<WifiNetwork>>,
    ) {
        /** Largest congestion score across 2.4 GHz channels, for chart normalization. Min 1. */
        val maxCongestion2_4: Int
            get() = stats2_4.maxOfOrNull { it.congestionScore }?.coerceAtLeast(1) ?: 1
    }

    /**
     * Interference weight of a single AP.
     *
     * RSSI is in dBm (typically -30 near, -90 far). We shift by +100 so the whole usable
     * range stays positive and a stronger AP yields a proportionally larger weight, then
     * clamp to at least 1 so even a barely-visible AP still registers as some interference.
     */
    private fun weightOf(rssi: Int): Int = (rssi + 100).coerceAtLeast(1)

    fun analyze(networks: List<WifiNetwork>): ChannelAnalysis {
        val aps2_4 = networks.filter { it.band == Band.GHZ_2_4 && it.channel in CHANNELS_2_4 }

        val stats = CHANNELS_2_4.map { channel ->
            val primary = aps2_4.filter { it.channel == channel }
            // 2.4 GHz channels are 5 MHz apart but a transmission is ~20-22 MHz wide, so a
            // signal on channel N bleeds onto every channel within +/-4 (see overlaps2Ghz).
            val overlapping = aps2_4.filter { ChannelUtils.overlaps2Ghz(it.channel, channel) }
            ChannelStat(
                channel = channel,
                apCount = primary.size,
                overlappingApCount = overlapping.size,
                congestionScore = overlapping.sumOf { weightOf(it.rssi) },
            )
        }

        // Best of 1/6/11 = the non-overlapping channel with the lowest weighted congestion.
        val recommendation = stats
            .filter { it.channel in NON_OVERLAPPING_2_4 }
            .minByOrNull { it.congestionScore }
            ?.let { Recommendation(it.channel, it.congestionScore, it.overlappingApCount) }

        val occupancy5 = networks
            .filter { it.band == Band.GHZ_5 && it.channel > 0 }
            .groupBy { it.channel }
            .mapValues { (_, aps) -> aps.sortedByDescending { it.rssi } }
            .toSortedMap()

        return ChannelAnalysis(stats, recommendation, occupancy5)
    }
}
