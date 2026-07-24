package com.artifexone.wifimapper.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.artifexone.wifimapper.data.db.SamplePoint
import com.artifexone.wifimapper.data.db.Survey
import java.io.File
import java.io.FileOutputStream

/**
 * Export helpers for surveys: CSV of sample points and PNG of the heatmap.
 *
 * On API 29+ files are written to the public Downloads collection via MediaStore
 * (no storage permission required). On older devices we fall back to the app's
 * external files directory. Both paths return a human-readable location string
 * suitable for a toast/snackbar.
 */
object SurveyExport {

    private const val SUBDIR = "WifiMapper"

    /**
     * Writes "x,y,rssi,timestampMs" CSV (with header) for [points].
     * @return the saved location/Uri string, or null on failure.
     */
    fun writeCsv(context: Context, survey: Survey, points: List<SamplePoint>): String? {
        val csv = buildString {
            append("x,y,rssi,timestampMs\n")
            for (p in points) {
                append(p.x).append(',')
                    .append(p.y).append(',')
                    .append(p.rssi).append(',')
                    .append(p.timestampMs).append('\n')
            }
        }
        val fileName = "${safeName(survey.name)}_${survey.id}.csv"
        return writeBytes(context, fileName, "text/csv", csv.toByteArray(Charsets.UTF_8))
    }

    /**
     * Saves [bitmap] as a PNG named [name] (extension added if missing).
     * @return the saved location/Uri string, or null on failure.
     */
    fun savePng(context: Context, bitmap: Bitmap, name: String): String? {
        val fileName = if (name.endsWith(".png", ignoreCase = true)) name else "$name.png"
        // Encode PNG to bytes first so both the MediaStore and fallback paths reuse it.
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            writeViaMediaStore(context, fileName, "image/png") { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } else {
            writeViaAppDir(context, fileName) { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        }
    }

    // ---- internals -------------------------------------------------------

    private fun writeBytes(
        context: Context,
        fileName: String,
        mime: String,
        bytes: ByteArray,
    ): String? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        writeViaMediaStore(context, fileName, mime) { out -> out.write(bytes); true }
    } else {
        writeViaAppDir(context, fileName) { out -> out.write(bytes); true }
    }

    /** API 29+: insert into Downloads/WifiMapper via MediaStore. Returns content Uri string. */
    private fun writeViaMediaStore(
        context: Context,
        fileName: String,
        mime: String,
        write: (java.io.OutputStream) -> Boolean,
    ): String? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(
                    MediaStore.Downloads.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/" + SUBDIR
                )
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
        }
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val uri = resolver.insert(collection, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { out ->
                if (!write(out)) throw java.io.IOException("write failed")
            } ?: return null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            "Downloads/$SUBDIR/$fileName"
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            null
        }
    }

    /** Pre-29 fallback: app-specific external files dir (no permission needed). */
    private fun writeViaAppDir(
        context: Context,
        fileName: String,
        write: (java.io.OutputStream) -> Boolean,
    ): String? {
        val dir = File(context.getExternalFilesDir(null), SUBDIR).apply { mkdirs() }
        val file = File(dir, fileName)
        return try {
            FileOutputStream(file).use { out ->
                if (!write(out)) throw java.io.IOException("write failed")
            }
            file.absolutePath
        } catch (e: Exception) {
            null
        }
    }

    private fun safeName(name: String): String =
        name.trim().replace(Regex("[^A-Za-z0-9_-]+"), "_").ifBlank { "survey" }
}
