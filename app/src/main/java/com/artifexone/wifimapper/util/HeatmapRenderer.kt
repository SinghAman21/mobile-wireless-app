package com.artifexone.wifimapper.util

import android.graphics.Bitmap
import android.graphics.Color

/**
 * Renders an RSSI heatmap [Bitmap] from scattered sample points using [Idw].
 *
 * The heatmap is computed on a coarse [gridSize] x [gridSize] grid (cheap: one IDW
 * evaluation per cell) and then the caller can upscale it to the display size by
 * drawing the bitmap into a larger rect with filtering enabled, which gives smooth
 * gradients for free.
 *
 * Colour mapping (signal strength -> hue):
 *   <= WEAK_DBM  (-90 dBm, weak)     -> red
 *      midpoint  (-65 dBm)           -> yellow
 *   >= STRONG_DBM(-40 dBm, strong)   -> green
 *
 * The fill is semi-transparent ([FILL_ALPHA]) so a background floor plan shows through.
 * Cells that fall outside the influence radius of every sample stay fully transparent,
 * leaving un-surveyed regions blank rather than guessing.
 */
object HeatmapRenderer {

    const val WEAK_DBM = -90f      // red end
    const val STRONG_DBM = -40f    // green end
    private const val FILL_ALPHA = 150   // 0..255; lets the floor plan bleed through

    /**
     * @param points normalized (0..1) samples with dBm values.
     * @param gridSize resolution of the computed grid (default 128).
     * @param maxRadius normalized influence radius; cells beyond this from any sample
     *   are transparent. Default 0.35 ~ a third of the canvas.
     * @return a [gridSize] x [gridSize] ARGB_8888 bitmap, or null if there are no points.
     */
    fun render(
        points: List<Idw.Sample>,
        gridSize: Int = 128,
        maxRadius: Float = 0.35f,
    ): Bitmap? {
        if (points.isEmpty()) return null

        val bmp = Bitmap.createBitmap(gridSize, gridSize, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(gridSize * gridSize)

        for (gy in 0 until gridSize) {
            // Sample at the centre of each cell -> map grid index to 0..1 coordinate.
            val ny = (gy + 0.5f) / gridSize
            for (gx in 0 until gridSize) {
                val nx = (gx + 0.5f) / gridSize
                val rssi = Idw.interpolateOrNull(points, nx, ny, maxRadius = maxRadius)
                pixels[gy * gridSize + gx] = if (rssi == null) {
                    Color.TRANSPARENT   // outside surveyed area
                } else {
                    colorForRssi(rssi)
                }
            }
        }

        bmp.setPixels(pixels, 0, gridSize, 0, 0, gridSize, gridSize)
        return bmp
    }

    /**
     * Maps a dBm value to an ARGB colour on the red -> yellow -> green ramp.
     * `t` is the strength fraction in 0..1 (0 = weak/red, 1 = strong/green).
     */
    fun colorForRssi(rssi: Float): Int {
        val t = ((rssi - WEAK_DBM) / (STRONG_DBM - WEAK_DBM)).coerceIn(0f, 1f)
        val (r, g) = if (t < 0.5f) {
            // red (255,0) -> yellow (255,255): ramp green up over first half
            255 to (2f * t * 255f).toInt()
        } else {
            // yellow (255,255) -> green (0,255): ramp red down over second half
            ((1f - (t - 0.5f) * 2f) * 255f).toInt() to 255
        }
        return Color.argb(FILL_ALPHA, r.coerceIn(0, 255), g.coerceIn(0, 255), 0)
    }
}
