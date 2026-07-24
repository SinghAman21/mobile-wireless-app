package com.artifexone.wifimapper.util

import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Inverse-Distance-Weighting (IDW) interpolation.
 *
 * Given a set of scattered measurements (here: RSSI values sampled at normalized
 * canvas coordinates), IDW estimates the value at an arbitrary query point as a
 * weighted average of the known samples, where each sample's weight is the inverse
 * of its distance to the query point raised to a power `p`:
 *
 *     w_i      = 1 / (d_i ^ p)
 *     estimate = Σ (w_i * value_i) / Σ w_i
 *
 * A higher `p` makes the surface "spikier" (nearer points dominate more strongly);
 * p = 2 is the classic Shepard's-method default and is a good fit for signal maps.
 *
 * Two guards:
 *  - EPSILON: if a sample sits (almost) exactly on the query point, d_i -> 0 would
 *    make w_i -> infinity. We clamp the distance to at least [EPSILON] so the math
 *    stays finite; effectively the coincident sample dominates, which is what we want.
 *  - maxRadius: samples farther than this (in normalized units) contribute nothing.
 *    This keeps far-away readings from bleeding across the whole map and lets callers
 *    leave un-surveyed regions blank (see [interpolateOrNull]).
 */
object Idw {

    /** Distances below this are treated as this value to avoid division by zero. */
    const val EPSILON = 1e-6

    /** A single known measurement in normalized (0..1) canvas space. */
    data class Sample(val x: Float, val y: Float, val value: Float)

    /**
     * Interpolate the value at ([qx], [qy]).
     *
     * @param power the IDW exponent p (default 2).
     * @param maxRadius only samples within this normalized distance are considered;
     *   null means "consider every sample".
     * @return the weighted estimate, or [Float.NaN] if no sample is within [maxRadius]
     *   (i.e. the point is outside the surveyed area). Callers should NaN-check.
     */
    fun interpolate(
        samples: List<Sample>,
        qx: Float,
        qy: Float,
        power: Double = 2.0,
        maxRadius: Float? = null,
    ): Float {
        if (samples.isEmpty()) return Float.NaN

        var weightSum = 0.0
        var weightedValueSum = 0.0
        var anyInRange = false

        for (s in samples) {
            val dx = (s.x - qx).toDouble()
            val dy = (s.y - qy).toDouble()
            val dist = sqrt(dx * dx + dy * dy)

            // Skip samples outside the influence radius entirely.
            if (maxRadius != null && dist > maxRadius) continue
            anyInRange = true

            val guarded = if (dist < EPSILON) EPSILON else dist
            val w = 1.0 / guarded.pow(power)
            weightSum += w
            weightedValueSum += w * s.value
        }

        if (!anyInRange || weightSum == 0.0) return Float.NaN
        return (weightedValueSum / weightSum).toFloat()
    }

    /** Convenience wrapper returning null (instead of NaN) when out of range. */
    fun interpolateOrNull(
        samples: List<Sample>,
        qx: Float,
        qy: Float,
        power: Double = 2.0,
        maxRadius: Float? = null,
    ): Float? {
        val v = interpolate(samples, qx, qy, power, maxRadius)
        return if (v.isNaN()) null else v
    }
}
