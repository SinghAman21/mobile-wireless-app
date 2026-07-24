package com.artifexone.wifimapper.ui.channels

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.artifexone.wifimapper.R
import com.artifexone.wifimapper.domain.ChannelAnalyzer
import com.artifexone.wifimapper.domain.WifiNetwork
import com.artifexone.wifimapper.ui.scan.WifiScanViewModel

@Composable
fun ChannelsScreen() {
    val viewModel: WifiScanViewModel = viewModel()

    // Drive the scanner's lifecycle with the composition.
    DisposableEffect(viewModel) {
        viewModel.onStart()
        onDispose { viewModel.onStop() }
    }

    val state by viewModel.state.collectAsStateWithLifecycle()
    val analysis = remember(state.networks) { ChannelAnalyzer.analyze(state.networks) }

    if (state.networks.isEmpty()) {
        EmptyState()
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text(
                text = stringResource(R.string.channels_title),
                style = MaterialTheme.typography.headlineSmall,
            )
        }
        item { RecommendationCard(analysis.recommendation) }
        item { Band2_4Section(analysis) }
        item {
            Text(
                text = stringResource(R.string.channels_5_header),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        if (analysis.occupancy5.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.channels_5_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(
                items = analysis.occupancy5.entries.toList(),
                key = { it.key },
            ) { (channel, aps) ->
                Occupancy5Row(channel = channel, aps = aps)
            }
        }
    }
}

@Composable
private fun EmptyState() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.channels_empty_title),
            style = MaterialTheme.typography.titleLarge,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.channels_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RecommendationCard(recommendation: ChannelAnalyzer.Recommendation?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            if (recommendation == null) {
                Text(
                    text = stringResource(R.string.channels_recommendation_none),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            } else {
                Text(
                    text = stringResource(
                        R.string.channels_recommendation_title,
                        recommendation.channel,
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(
                        R.string.channels_recommendation_reason,
                        recommendation.overlappingApCount,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

@Composable
private fun Band2_4Section(analysis: ChannelAnalyzer.ChannelAnalysis) {
    Column {
        Text(
            text = stringResource(R.string.channels_2_4_header),
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.channels_2_4_axis_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        CongestionBarChart(
            stats = analysis.stats2_4,
            maxCongestion = analysis.maxCongestion2_4,
            recommendedChannel = analysis.recommendation?.channel,
        )
    }
}

/**
 * Bar chart across 2.4 GHz channels 1..13. Bar height is the normalized congestion score,
 * colour ramps green (clear) -> red (congested), and the recommended channel is outlined.
 */
@Composable
private fun CongestionBarChart(
    stats: List<ChannelAnalyzer.ChannelStat>,
    maxCongestion: Int,
    recommendedChannel: Int?,
) {
    val density = LocalDensity.current
    val labelColor = MaterialTheme.colorScheme.onSurface
    val recommendedOutline = MaterialTheme.colorScheme.primary
    val clear = Color(0xFF2E7D32)   // green
    val busy = Color(0xFFC62828)    // red

    val labelPx = with(density) { 11.sp.toPx() }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp),
    ) {
        val count = stats.size
        if (count == 0) return@Canvas

        val topLabelSpace = labelPx * 1.6f      // room for the AP-count number above a bar
        val bottomLabelSpace = labelPx * 1.6f   // room for the channel number below the axis
        val slot = size.width / count
        val barWidth = slot * 0.62f
        val chartBottom = size.height - bottomLabelSpace
        val chartTop = topLabelSpace
        val chartHeight = (chartBottom - chartTop).coerceAtLeast(1f)

        stats.forEachIndexed { index, stat ->
            val fraction = stat.congestionScore.toFloat() / maxCongestion
            val barHeight = chartHeight * fraction
            val left = index * slot + (slot - barWidth) / 2f
            val top = chartBottom - barHeight
            val color = lerp(clear, busy, fraction.coerceIn(0f, 1f))

            drawRect(
                color = color,
                topLeft = androidx.compose.ui.geometry.Offset(left, top),
                size = androidx.compose.ui.geometry.Size(barWidth, barHeight),
            )

            // Outline the recommended channel so it stands out from the ramp.
            if (stat.channel == recommendedChannel) {
                drawRect(
                    color = recommendedOutline,
                    topLeft = androidx.compose.ui.geometry.Offset(left - 2f, chartTop),
                    size = androidx.compose.ui.geometry.Size(barWidth + 4f, chartBottom - chartTop),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f),
                )
            }

            val centerX = left + barWidth / 2f
            drawIntoCanvas { canvas ->
                val paint = android.graphics.Paint().apply {
                    this.color = labelColor.toArgb()
                    textSize = labelPx
                    textAlign = android.graphics.Paint.Align.CENTER
                    isAntiAlias = true
                }
                // AP count above the bar.
                canvas.nativeCanvas.drawText(
                    stat.apCount.toString(),
                    centerX,
                    top - labelPx * 0.4f,
                    paint,
                )
                // Channel number below the axis.
                canvas.nativeCanvas.drawText(
                    stat.channel.toString(),
                    centerX,
                    size.height - labelPx * 0.3f,
                    paint,
                )
            }
        }
    }
}

@Composable
private fun Occupancy5Row(channel: Int, aps: List<WifiNetwork>) {
    val strongest = aps.firstOrNull()
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.channels_5_channel_label, channel),
                    style = MaterialTheme.typography.titleSmall,
                )
                if (strongest != null) {
                    Text(
                        text = stringResource(
                            R.string.channels_5_strongest,
                            strongest.displaySsid,
                            strongest.rssi,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                text = stringResource(R.string.channels_5_ap_count, aps.size),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
