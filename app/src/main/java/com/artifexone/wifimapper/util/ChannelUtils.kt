package com.artifexone.wifimapper.util

import com.artifexone.wifimapper.domain.Band

object ChannelUtils {

    fun bandOf(freqMhz: Int): Band = when (freqMhz) {
        in 2400..2500 -> Band.GHZ_2_4
        in 4900..5899 -> Band.GHZ_5
        in 5925..7125 -> Band.GHZ_6
        else -> Band.UNKNOWN
    }

    /**
     * Frequency (MHz) -> channel number. 2.4 GHz channels are 5 MHz apart starting
     * at 2412 (ch 1); ch 14 is a special case at 2484. 5/6 GHz use (f - base) / 5.
     */
    fun channelOf(freqMhz: Int): Int = when {
        freqMhz == 2484 -> 14
        freqMhz in 2412..2472 -> (freqMhz - 2407) / 5
        freqMhz in 4900..5899 -> (freqMhz - 5000) / 5
        freqMhz in 5925..7125 -> (freqMhz - 5950) / 5
        else -> -1
    }

    /**
     * In 2.4 GHz a 20 MHz transmission on channel N overlaps neighbours within
     * +/-4 channels (channels are 5 MHz apart, signal is ~22 MHz wide).
     */
    fun overlaps2Ghz(channelA: Int, channelB: Int): Boolean =
        kotlin.math.abs(channelA - channelB) < 5
}
