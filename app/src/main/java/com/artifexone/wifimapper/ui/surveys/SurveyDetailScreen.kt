package com.artifexone.wifimapper.ui.surveys

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.artifexone.wifimapper.R
import com.artifexone.wifimapper.data.db.SamplePoint
import com.artifexone.wifimapper.data.db.Survey
import com.artifexone.wifimapper.data.wifi.ScanState
import com.artifexone.wifimapper.ui.scan.WifiScanViewModel
import com.artifexone.wifimapper.util.HeatmapRenderer
import com.artifexone.wifimapper.util.Idw
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

/** ViewModelProvider.Factory so the detail VM can receive its surveyId. */
private class DetailVmFactory(
    private val app: Application,
    private val surveyId: Long,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        SurveyDetailViewModel(app, surveyId) as T
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SurveyDetailScreen(surveyId: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as Application
    val viewModel: SurveyDetailViewModel =
        viewModel(factory = DetailVmFactory(app, surveyId))
    val scanViewModel: WifiScanViewModel = viewModel()

    val survey by viewModel.survey.collectAsStateWithLifecycle()
    val points by viewModel.points.collectAsStateWithLifecycle()
    val scanState by scanViewModel.state.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    // Drive the Wi-Fi scanner while this screen is resumed (needed for live sampling).
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> scanViewModel.onStart()
                Lifecycle.Event.ON_STOP -> scanViewModel.onStop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Relay one-shot VM messages to the snackbar.
    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    // Regenerate the heatmap bitmap off the main thread whenever the points change.
    val heatmap by produceState<Bitmap?>(initialValue = null, points) {
        value = withContext(Dispatchers.Default) {
            val samples = points.map { Idw.Sample(it.x, it.y, it.rssi.toFloat()) }
            HeatmapRenderer.render(samples)
        }
    }

    // Load the background image (if any) into an ImageBitmap, null-guarded.
    val backgroundBitmap by produceState<ImageBitmap?>(
        initialValue = null,
        survey?.backgroundImageUri,
    ) {
        val uriStr = survey?.backgroundImageUri
        value = if (uriStr == null) null else withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(Uri.parse(uriStr)).use { stream ->
                    BitmapFactory.decodeStream(stream)?.asImageBitmap()
                }
            }.getOrNull()
        }
    }

    val liveRssi = remember(scanState, survey) { currentTargetRssi(scanState, survey) }
    val targetNotVisibleMsg = stringResource(R.string.survey_target_not_visible)

    var pendingDeletePoint by remember { mutableStateOf<SamplePoint?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(survey?.name ?: "") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.survey_back),
                        )
                    }
                },
                actions = {
                    TextButton(onClick = { viewModel.exportCsv() }) {
                        Text(stringResource(R.string.survey_export_csv))
                    }
                    TextButton(onClick = { viewModel.exportPng(heatmap) }) {
                        Text(stringResource(R.string.survey_export_png))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
        ) {
            StatusRow(survey = survey, liveRssi = liveRssi)

            Spacer(Modifier.height(12.dp))

            SurveyCanvas(
                points = points,
                heatmap = heatmap,
                background = backgroundBitmap,
                onSample = { nx, ny ->
                    // Sample the CURRENT rssi of the target; if not visible, warn and skip.
                    val rssi = currentTargetRssi(scanState, survey)
                    if (rssi == null) {
                        viewModel.emitMessage(targetNotVisibleMsg)
                    } else {
                        viewModel.addSample(nx, ny, rssi)
                    }
                },
                onLongPressPoint = { point -> pendingDeletePoint = point },
            )

            Spacer(Modifier.height(12.dp))
            LegendRow()

            if (points.size < 3) {
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.survey_hint_few_points),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    pendingDeletePoint?.let { point ->
        AlertDialog(
            onDismissRequest = { pendingDeletePoint = null },
            title = { Text(stringResource(R.string.survey_delete_point_title)) },
            text = { Text(stringResource(R.string.survey_delete_point_message)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deletePoint(point.id)
                    pendingDeletePoint = null
                }) { Text(stringResource(R.string.survey_delete_point_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletePoint = null }) {
                    Text(stringResource(R.string.survey_cancel))
                }
            },
        )
    }
}

/**
 * Resolves the current RSSI of the survey's target from the live scan:
 *  - if [Survey.targetBssid] is set, match that exact AP;
 *  - else the strongest AP whose SSID equals [Survey.targetSsid];
 *  - else (no target configured) the strongest AP overall.
 * Returns null when the target isn't currently visible.
 */
private fun currentTargetRssi(state: ScanState, survey: Survey?): Int? {
    val nets = state.networks
    if (nets.isEmpty()) return null
    val bssid = survey?.targetBssid
    val ssid = survey?.targetSsid
    return when {
        !bssid.isNullOrBlank() ->
            nets.firstOrNull { it.bssid.equals(bssid, ignoreCase = true) }?.rssi
        !ssid.isNullOrBlank() ->
            nets.filter { it.ssid == ssid }.maxByOrNull { it.rssi }?.rssi
        else -> nets.maxByOrNull { it.rssi }?.rssi  // networks already sorted, but be safe
    }
}

@Composable
private fun StatusRow(survey: Survey?, liveRssi: Int?) {
    val targetLabel = survey?.targetSsid?.takeIf { it.isNotBlank() }
        ?.let { stringResource(R.string.survey_status_target, it) }
        ?: stringResource(R.string.survey_status_target_none)
    val rssiLabel = liveRssi?.let { stringResource(R.string.survey_status_rssi, it) }
        ?: stringResource(R.string.survey_status_rssi_none)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(targetLabel, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(
            rssiLabel,
            style = MaterialTheme.typography.titleMedium,
            color = if (liveRssi != null) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.error,
        )
    }
    Text(
        stringResource(R.string.survey_sampling_on),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Normalized distance under which a long-press is treated as "on" a point. */
private const val TAP_HIT_RADIUS = 0.05f

@Composable
private fun SurveyCanvas(
    points: List<SamplePoint>,
    heatmap: Bitmap?,
    background: ImageBitmap?,
    onSample: (nx: Float, ny: Float) -> Unit,
    onLongPressPoint: (SamplePoint) -> Unit,
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val dotColor = MaterialTheme.colorScheme.onSurface
    val labelColor = MaterialTheme.colorScheme.surface

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(points, heatmap) {
                    detectTapGestures(
                        onTap = { offset ->
                            val nx = (offset.x / size.width).coerceIn(0f, 1f)
                            val ny = (offset.y / size.height).coerceIn(0f, 1f)
                            onSample(nx, ny)
                        },
                        onLongPress = { offset ->
                            // Delete the nearest point if the press is close enough.
                            val nx = offset.x / size.width
                            val ny = offset.y / size.height
                            val hit = points.minByOrNull { p ->
                                val dx = p.x - nx
                                val dy = p.y - ny
                                sqrt(dx * dx + dy * dy)
                            }
                            if (hit != null) {
                                val dx = hit.x - nx
                                val dy = hit.y - ny
                                if (sqrt(dx * dx + dy * dy) <= TAP_HIT_RADIUS) {
                                    onLongPressPoint(hit)
                                }
                            }
                        },
                    )
                },
        ) {
            // Layer 1: background image if available, else a light grid.
            if (background != null) {
                drawImage(
                    image = background,
                    dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()),
                )
            } else {
                drawGrid(gridColor)
            }

            // Layer 2: the IDW heatmap, upscaled to fill the canvas. The native
            // bitmap draw uses bilinear filtering by default -> smooth gradient.
            heatmap?.let { bmp ->
                drawIntoCanvas { canvas ->
                    val paint = android.graphics.Paint().apply { isFilterBitmap = true }
                    val src = android.graphics.Rect(0, 0, bmp.width, bmp.height)
                    val dst = android.graphics.Rect(0, 0, size.width.toInt(), size.height.toInt())
                    canvas.nativeCanvas.drawBitmap(bmp, src, dst, paint)
                }
            }

            // Layer 3: sample points as dots with rssi labels.
            drawPoints(points, dotColor, labelColor)
        }
    }
}

/** Draws a light reference grid when there is no background floor plan. */
private fun DrawScope.drawGrid(color: Color) {
    val divisions = 8
    for (i in 0..divisions) {
        val f = i / divisions.toFloat()
        drawLine(color, Offset(f * size.width, 0f), Offset(f * size.width, size.height), 1f)
        drawLine(color, Offset(0f, f * size.height), Offset(size.width, f * size.height), 1f)
    }
}

private fun DrawScope.drawPoints(points: List<SamplePoint>, dot: Color, label: Color) {
    val radius = 10f
    val textPaint = android.graphics.Paint().apply {
        color = label.let { android.graphics.Color.argb(255, (it.red * 255).toInt(), (it.green * 255).toInt(), (it.blue * 255).toInt()) }
        textSize = 22f
        textAlign = android.graphics.Paint.Align.CENTER
        isAntiAlias = true
    }
    for (p in points) {
        val cx = p.x * size.width
        val cy = p.y * size.height
        drawCircle(dot, radius, Offset(cx, cy))
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawText("${p.rssi}", cx, cy - radius - 4f, textPaint)
        }
    }
}

@Composable
private fun LegendRow() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            stringResource(R.string.survey_legend_strong),
            style = MaterialTheme.typography.labelSmall,
        )
        Spacer(Modifier.width(8.dp))
        // A simple green -> yellow -> red gradient bar.
        Box(
            modifier = Modifier
                .weight(1f)
                .height(12.dp),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val steps = 32
                for (i in 0 until steps) {
                    val t = i / (steps - 1f)               // 0 = strong (green), 1 = weak (red)
                    val rssi = HeatmapRenderer.STRONG_DBM +
                        t * (HeatmapRenderer.WEAK_DBM - HeatmapRenderer.STRONG_DBM)
                    val argb = HeatmapRenderer.colorForRssi(rssi)
                    drawRect(
                        color = Color(argb).copy(alpha = 1f),
                        topLeft = Offset(t * size.width, 0f),
                        size = Size(size.width / steps + 1f, size.height),
                    )
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            stringResource(R.string.survey_legend_weak),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}
